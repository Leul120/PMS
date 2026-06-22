package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.BudgetRequest;
import com.procurement.procurementservice.dto.BudgetResponse;
import com.procurement.procurementservice.entity.TenantBudget;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.TenantBudgetRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class BudgetService {

    private final TenantBudgetRepository budgetRepository;

    @Transactional(readOnly = true)
    public List<BudgetResponse> list(boolean activeOnly) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<TenantBudget> budgets = activeOnly
            ? budgetRepository.findByTenantIdAndActiveTrueOrderByPeriodStartDesc(tenantId)
            : budgetRepository.findByTenantIdOrderByPeriodStartDesc(tenantId);
        return budgets.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BudgetResponse get(Long id) {
        return toResponse(require(id));
    }

    @Transactional
    public BudgetResponse create(BudgetRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        validatePeriod(request);
        TenantBudget b = new TenantBudget();
        b.setTenantId(tenantId);
        applyRequest(b, request);
        b.setReservedAmount(BigDecimal.ZERO);
        b.setCommittedAmount(BigDecimal.ZERO);
        b.setCreatedAt(LocalDateTime.now());
        b.setUpdatedAt(LocalDateTime.now());
        return toResponse(budgetRepository.save(b));
    }

    @Transactional
    public BudgetResponse update(Long id, BudgetRequest request) {
        TenantBudget b = require(id);
        validatePeriod(request);
        BigDecimal used = b.getReservedAmount().add(b.getCommittedAmount());
        if (request.getAmount().compareTo(used) < 0) {
            throw new RuntimeException("Budget amount cannot be less than reserved+committed (" + used + ")");
        }
        applyRequest(b, request);
        b.setUpdatedAt(LocalDateTime.now());
        return toResponse(budgetRepository.save(b));
    }

    /**
     * Soft-reserve funds on PR submit. No-op when no matching budget exists
     * (tenants without budgets configured are unrestricted).
     */
    @Transactional
    @DistributedLock(key = "'budget:reserve:' + #tenantId", waitTime = 5, leaseTime = 30)
    public void reserve(Long tenantId, String department, String costCenter,
                        BigDecimal amount, String currency) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return;
        Optional<TenantBudget> match = findBestMatch(tenantId, department, costCenter, currency);
        if (match.isEmpty()) {
            log.debug("No budget configured for tenant {} — skipping reserve", tenantId);
            return;
        }
        TenantBudget b = match.get();
        if (b.available().compareTo(amount) < 0) {
            throw new RuntimeException("Insufficient budget available ("
                + b.available() + " " + b.getCurrency()
                + ") for amount " + amount
                + (b.getName() != null ? " [" + b.getName() + "]" : ""));
        }
        b.setReservedAmount(b.getReservedAmount().add(amount));
        b.setUpdatedAt(LocalDateTime.now());
        budgetRepository.save(b);
        log.info("Reserved {} on budget {} (tenant {})", amount, b.getId(), tenantId);
    }

    /** Move reserved → committed (PR/PO approve). If nothing reserved, commit directly. */
    @Transactional
    @DistributedLock(key = "'budget:commit:' + #tenantId", waitTime = 5, leaseTime = 30)
    public void commit(Long tenantId, String department, String costCenter,
                       BigDecimal amount, String currency, boolean hadReservation) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return;
        Optional<TenantBudget> match = findBestMatch(tenantId, department, costCenter, currency);
        if (match.isEmpty()) return;
        TenantBudget b = match.get();
        if (hadReservation) {
            BigDecimal release = amount.min(b.getReservedAmount());
            b.setReservedAmount(b.getReservedAmount().subtract(release));
            b.setCommittedAmount(b.getCommittedAmount().add(amount));
        } else {
            if (b.available().compareTo(amount) < 0) {
                throw new RuntimeException("Insufficient budget available ("
                    + b.available() + " " + b.getCurrency() + ") for amount " + amount);
            }
            b.setCommittedAmount(b.getCommittedAmount().add(amount));
        }
        b.setUpdatedAt(LocalDateTime.now());
        budgetRepository.save(b);
        log.info("Committed {} on budget {} (tenant {})", amount, b.getId(), tenantId);
    }

    /** Release reserved (reject/cancel before commit) or adjust committed delta (change order). */
    @Transactional
    @DistributedLock(key = "'budget:release:' + #tenantId", waitTime = 5, leaseTime = 30)
    public void releaseReserved(Long tenantId, String department, String costCenter,
                                BigDecimal amount, String currency) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return;
        Optional<TenantBudget> match = findBestMatch(tenantId, department, costCenter, currency);
        if (match.isEmpty()) return;
        TenantBudget b = match.get();
        BigDecimal release = amount.min(b.getReservedAmount());
        b.setReservedAmount(b.getReservedAmount().subtract(release));
        b.setUpdatedAt(LocalDateTime.now());
        budgetRepository.save(b);
    }

    @Transactional
    @DistributedLock(key = "'budget:adjust:' + #tenantId", waitTime = 5, leaseTime = 30)
    public void adjustCommitted(Long tenantId, String department, String costCenter,
                                BigDecimal delta, String currency) {
        if (delta == null || delta.compareTo(BigDecimal.ZERO) == 0) return;
        Optional<TenantBudget> match = findBestMatch(tenantId, department, costCenter, currency);
        if (match.isEmpty()) return;
        TenantBudget b = match.get();
        if (delta.compareTo(BigDecimal.ZERO) > 0 && b.available().compareTo(delta) < 0) {
            throw new RuntimeException("Insufficient budget for change-order increase of " + delta);
        }
        b.setCommittedAmount(b.getCommittedAmount().add(delta));
        if (b.getCommittedAmount().compareTo(BigDecimal.ZERO) < 0) {
            b.setCommittedAmount(BigDecimal.ZERO);
        }
        b.setUpdatedAt(LocalDateTime.now());
        budgetRepository.save(b);
    }

    private Optional<TenantBudget> findBestMatch(Long tenantId, String department,
                                                 String costCenter, String currency) {
        LocalDate today = LocalDate.now();
        List<TenantBudget> candidates = budgetRepository
            .findByTenantIdAndActiveTrueAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqual(
                tenantId, today, today);
        String cur = currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : null;
        return candidates.stream()
            .filter(b -> cur == null || b.getCurrency() == null || b.getCurrency().equalsIgnoreCase(cur))
            .filter(b -> matchesOptional(b.getDepartment(), department))
            .filter(b -> matchesOptional(b.getCostCenter(), costCenter))
            .max(Comparator
                .comparingInt((TenantBudget b) -> specificity(b.getDepartment(), b.getCostCenter()))
                .thenComparing(TenantBudget::getAmount));
    }

    /** Prefer more specific (dept+cc) over broad budgets. */
    private static int specificity(String department, String costCenter) {
        int score = 0;
        if (department != null && !department.isBlank()) score += 2;
        if (costCenter != null && !costCenter.isBlank()) score += 1;
        return score;
    }

    private static boolean matchesOptional(String budgetField, String docField) {
        if (budgetField == null || budgetField.isBlank()) return true; // wildcard
        if (docField == null || docField.isBlank()) return false;
        return budgetField.equalsIgnoreCase(docField.trim());
    }

    private void applyRequest(TenantBudget b, BudgetRequest request) {
        b.setName(request.getName());
        b.setDepartment(blankToNull(request.getDepartment()));
        b.setCostCenter(blankToNull(request.getCostCenter()));
        b.setPeriodStart(request.getPeriodStart());
        b.setPeriodEnd(request.getPeriodEnd());
        b.setAmount(request.getAmount());
        b.setCurrency(request.getCurrency() != null && !request.getCurrency().isBlank()
            ? request.getCurrency().trim().toUpperCase() : "USD");
        if (request.getActive() != null) b.setActive(request.getActive());
    }

    private void validatePeriod(BudgetRequest request) {
        if (request.getPeriodEnd().isBefore(request.getPeriodStart())) {
            throw new RuntimeException("periodEnd must be on or after periodStart");
        }
    }

    private TenantBudget require(Long id) {
        return budgetRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Budget not found"));
    }

    private BudgetResponse toResponse(TenantBudget b) {
        return BudgetResponse.builder()
            .id(b.getId())
            .name(b.getName())
            .department(b.getDepartment())
            .costCenter(b.getCostCenter())
            .periodStart(b.getPeriodStart())
            .periodEnd(b.getPeriodEnd())
            .amount(b.getAmount())
            .reservedAmount(b.getReservedAmount())
            .committedAmount(b.getCommittedAmount())
            .availableAmount(b.available())
            .currency(b.getCurrency())
            .active(b.isActive())
            .createdAt(b.getCreatedAt())
            .updatedAt(b.getUpdatedAt())
            .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
