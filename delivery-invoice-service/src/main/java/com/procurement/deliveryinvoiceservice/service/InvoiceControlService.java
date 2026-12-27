package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.*;
import com.procurement.deliveryinvoiceservice.entity.*;
import com.procurement.deliveryinvoiceservice.repository.*;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class InvoiceControlService {
    private final InvoiceControlPolicyRepository policyRepository;
    private final InvoiceApprovalRuleRepository ruleRepository;
    private final AccountingPeriodRepository periodRepository;
    private final InvoiceApprovalDelegationRepository delegationRepository;
    private final InvoiceRepository invoiceRepository;

    @Transactional(readOnly = true)
    public InvoiceControlPolicy getPolicy() {
        return effectivePolicy(TenantContext.requireCurrentTenant());
    }

    @Transactional
    public InvoiceControlPolicy updatePolicy(InvoiceControlPolicyRequest request, Long actorId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InvoiceControlPolicy policy = policyRepository.findByTenantId(tenantId).orElseGet(() -> {
            InvoiceControlPolicy created = defaults(tenantId);
            created.setTenantId(tenantId);
            return created;
        });
        policy.setUnusuallyHighAmount(request.getUnusuallyHighAmount());
        policy.setSimilarInvoiceWindowDays(request.getSimilarInvoiceWindowDays());
        policy.setSplitInvoiceWindowDays(request.getSplitInvoiceWindowDays());
        policy.setRequireSeparateSubmitterApprover(request.getRequireSeparateSubmitterApprover());
        policy.setEnforceOpenAccountingPeriod(request.getEnforceOpenAccountingPeriod());
        policy.setDefaultApproverRole(normalizeRole(request.getDefaultApproverRole()));
        policy.setHighValueApproverRole(normalizeRole(request.getHighValueApproverRole()));
        policy.setUpdatedAt(LocalDateTime.now());
        policy.setUpdatedBy(actorId);
        return policyRepository.save(policy);
    }

    @Transactional(readOnly = true)
    public List<InvoiceApprovalRule> listRules() {
        return ruleRepository.findAllByOrderByPriorityAsc();
    }

    @Transactional
    public InvoiceApprovalRule createRule(InvoiceApprovalRuleRequest request) {
        if (request.getMinimumAmount() != null && request.getMaximumAmount() != null
                && request.getMinimumAmount().compareTo(request.getMaximumAmount()) > 0) {
            throw new RuntimeException("Approval-rule minimum amount cannot exceed maximum amount");
        }
        if (request.getApproverUserId() == null && blank(request.getApproverRole())) {
            throw new RuntimeException("Approval rule requires an approver user or role");
        }
        InvoiceApprovalRule rule = new InvoiceApprovalRule();
        rule.setTenantId(TenantContext.requireCurrentTenant());
        rule.setName(request.getName().trim());
        rule.setMinimumAmount(request.getMinimumAmount());
        rule.setMaximumAmount(request.getMaximumAmount());
        rule.setDepartment(trim(request.getDepartment()));
        rule.setCostCenter(trim(request.getCostCenter()));
        rule.setCategory(trim(request.getCategory()));
        rule.setVendorRisk(trim(request.getVendorRisk()));
        rule.setApproverUserId(request.getApproverUserId());
        rule.setApproverRole(normalizeRole(request.getApproverRole()));
        rule.setPriority(request.getPriority() != null ? request.getPriority() : 100);
        rule.setActive(request.getActive() == null || request.getActive());
        return ruleRepository.save(rule);
    }

    @Transactional
    public void deactivateRule(Long ruleId) {
        InvoiceApprovalRule rule = ruleRepository.findById(ruleId)
            .orElseThrow(() -> new RuntimeException("Invoice approval rule not found: " + ruleId));
        rule.setActive(false);
        ruleRepository.save(rule);
    }

    @Transactional(readOnly = true)
    public List<AccountingPeriod> listPeriods() {
        return periodRepository.findAllByOrderByStartDateDesc();
    }

    @Transactional
    public AccountingPeriod createPeriod(AccountingPeriodRequest request, Long actorId) {
        if (request.getEndDate().isBefore(request.getStartDate())) {
            throw new RuntimeException("Accounting period end date cannot precede its start date");
        }
        boolean overlaps = periodRepository.findAll().stream().anyMatch(period ->
            !request.getEndDate().isBefore(period.getStartDate())
                && !request.getStartDate().isAfter(period.getEndDate()));
        if (overlaps) throw new RuntimeException("Accounting period overlaps an existing period");
        AccountingPeriod period = new AccountingPeriod();
        period.setTenantId(TenantContext.requireCurrentTenant());
        period.setName(request.getName().trim());
        period.setStartDate(request.getStartDate());
        period.setEndDate(request.getEndDate());
        period.setStatus(validPeriodStatus(request.getStatus()));
        period.setChangedBy(actorId);
        period.setChangedAt(LocalDateTime.now());
        return periodRepository.save(period);
    }

    @Transactional
    public AccountingPeriod setPeriodStatus(Long periodId, String status, Long actorId) {
        AccountingPeriod period = periodRepository.findById(periodId)
            .orElseThrow(() -> new RuntimeException("Accounting period not found: " + periodId));
        period.setStatus(validPeriodStatus(status));
        period.setChangedBy(actorId);
        period.setChangedAt(LocalDateTime.now());
        return periodRepository.save(period);
    }

    @Transactional(readOnly = true)
    public List<InvoiceApprovalDelegation> listDelegations() {
        return delegationRepository.findAllByOrderByStartDateDesc();
    }

    @Transactional
    public InvoiceApprovalDelegation createDelegation(InvoiceDelegationRequest request) {
        if (request.getDelegatorId().equals(request.getDelegateId())) {
            throw new RuntimeException("Approver cannot delegate to the same user");
        }
        if (request.getEndDate().isBefore(request.getStartDate())) {
            throw new RuntimeException("Delegation end date cannot precede its start date");
        }
        InvoiceApprovalDelegation delegation = new InvoiceApprovalDelegation();
        delegation.setTenantId(TenantContext.requireCurrentTenant());
        delegation.setDelegatorId(request.getDelegatorId());
        delegation.setDelegateId(request.getDelegateId());
        delegation.setStartDate(request.getStartDate());
        delegation.setEndDate(request.getEndDate());
        delegation.setReason(trim(request.getReason()));
        delegation.setActive(true);
        delegation.setCreatedAt(LocalDateTime.now());
        return delegationRepository.save(delegation);
    }

    @Transactional
    public void deactivateDelegation(Long delegationId) {
        InvoiceApprovalDelegation delegation = delegationRepository.findById(delegationId)
            .orElseThrow(() -> new RuntimeException("Invoice delegation not found: " + delegationId));
        delegation.setActive(false);
        delegationRepository.save(delegation);
    }

    public void enrichAndEvaluateSubmission(Invoice invoice, Map<String, Object> purchaseOrder, Long submittedBy) {
        invoice.setSubmittedBy(submittedBy);
        invoice.setAccountingDate(invoice.getInvoiceDate());
        invoice.setDepartment(stringValue(purchaseOrder.get("department")));
        invoice.setCostCenter(stringValue(purchaseOrder.get("costCenter")));
        invoice.setCategory(firstLineCategory(purchaseOrder));
        invoice.setVendorRisk(stringValue(purchaseOrder.get("vendorRisk")));

        InvoiceControlPolicy policy = effectivePolicy(invoice.getTenantId());
        InvoiceApprovalRule rule = ruleRepository.findByActiveTrueOrderByPriorityAsc().stream()
            .filter(candidate -> matches(candidate, invoice))
            .findFirst().orElse(null);
        if (rule != null) {
            invoice.setAssignedApproverId(rule.getApproverUserId());
            invoice.setRequiredApproverRole(rule.getApproverRole());
        } else {
            invoice.setRequiredApproverRole(
                invoice.getInvoiceAmount().compareTo(policy.getUnusuallyHighAmount()) >= 0
                    && !blank(policy.getHighValueApproverRole())
                    ? policy.getHighValueApproverRole()
                    : policy.getDefaultApproverRole());
        }
        applyFraudControls(invoice, policy);
        assertAccountingDateOpen(invoice.getAccountingDate(), policy);
    }

    public void assertApprovalAllowed(Invoice invoice, Long actorId) {
        InvoiceControlPolicy policy = effectivePolicy(invoice.getTenantId());
        if (Boolean.TRUE.equals(policy.getRequireSeparateSubmitterApprover())
                && actorId != null && actorId.equals(invoice.getSubmittedBy())) {
            throw new RuntimeException("Separation of duties prevents the invoice submitter from approving it");
        }
        if (invoice.getAssignedApproverId() != null
                && !invoice.getAssignedApproverId().equals(actorId)
                && !isActiveDelegate(invoice.getAssignedApproverId(), actorId)) {
            throw new RuntimeException("Invoice is assigned to another approver and no active delegation applies");
        }
        if (!blank(invoice.getRequiredApproverRole()) && !currentUserHasRole(invoice.getRequiredApproverRole())) {
            throw new RuntimeException("Invoice requires approver role " + invoice.getRequiredApproverRole());
        }
        assertAccountingDateOpen(invoice.getAccountingDate(), policy);
    }

    public void assertPostingAllowed(Invoice invoice) {
        assertAccountingDateOpen(invoice.getAccountingDate(), effectivePolicy(invoice.getTenantId()));
        if (Boolean.TRUE.equals(invoice.getPaymentHold())) {
            throw new RuntimeException("Invoice is on payment hold: " + invoice.getPaymentHoldReason());
        }
    }

    private void applyFraudControls(Invoice invoice, InvoiceControlPolicy policy) {
        List<String> flags = new ArrayList<>();
        int score = 0;
        if (invoice.getInvoiceAmount().compareTo(policy.getUnusuallyHighAmount()) >= 0) {
            flags.add("UNUSUALLY_HIGH_AMOUNT");
            score += 40;
        }

        LocalDate invoiceDate = invoice.getInvoiceDate();
        List<Invoice> vendorInvoices = invoiceRepository.findByVendorId(invoice.getVendorId()).stream()
            .filter(existing -> existing.getInvoiceDate() != null
                && Math.abs(ChronoUnit.DAYS.between(existing.getInvoiceDate(), invoiceDate))
                    <= policy.getSimilarInvoiceWindowDays())
            .toList();
        String normalizedNumber = normalizeInvoiceNumber(invoice.getVendorInvoiceNumber());
        if (!normalizedNumber.isBlank() && vendorInvoices.stream().anyMatch(existing -> {
            String existingNumber = normalizeInvoiceNumber(existing.getVendorInvoiceNumber());
            return !existingNumber.isBlank() && levenshtein(normalizedNumber, existingNumber) <= 2;
        })) {
            flags.add("SIMILAR_INVOICE_REFERENCE");
            score += 35;
        }

        BigDecimal nearbyPoInvoices = vendorInvoices.stream()
            .filter(existing -> Objects.equals(existing.getPoId(), invoice.getPoId()))
            .filter(existing -> Math.abs(ChronoUnit.DAYS.between(existing.getInvoiceDate(), invoiceDate))
                <= policy.getSplitInvoiceWindowDays())
            .map(Invoice::getInvoiceAmount)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (invoice.getInvoiceAmount().compareTo(policy.getUnusuallyHighAmount()) < 0
                && nearbyPoInvoices.signum() > 0
                && nearbyPoInvoices.add(invoice.getInvoiceAmount()).compareTo(policy.getUnusuallyHighAmount()) >= 0) {
            flags.add("POTENTIAL_SPLIT_INVOICE");
            score += 35;
        }

        invoice.setFraudRiskScore(Math.min(100, score));
        invoice.setFraudFlags(String.join(",", flags));
        invoice.setFraudReviewRequired(!flags.isEmpty());
        if (!flags.isEmpty()) {
            invoice.setPaymentHold(true);
            invoice.setPaymentHoldReason("Automated controls: " + String.join(", ", flags));
        }
    }

    private void assertAccountingDateOpen(LocalDate accountingDate, InvoiceControlPolicy policy) {
        if (!Boolean.TRUE.equals(policy.getEnforceOpenAccountingPeriod())) return;
        LocalDate date = accountingDate != null ? accountingDate : LocalDate.now();
        List<AccountingPeriod> matching = periodRepository
            .findByStartDateLessThanEqualAndEndDateGreaterThanEqual(date, date);
        if (matching.stream().noneMatch(period -> "OPEN".equals(period.getStatus()))) {
            throw new RuntimeException("Accounting date " + date + " is not in an open accounting period");
        }
    }

    private boolean matches(InvoiceApprovalRule rule, Invoice invoice) {
        BigDecimal amount = invoice.getInvoiceAmount();
        return (rule.getMinimumAmount() == null || amount.compareTo(rule.getMinimumAmount()) >= 0)
            && (rule.getMaximumAmount() == null || amount.compareTo(rule.getMaximumAmount()) <= 0)
            && dimension(rule.getDepartment(), invoice.getDepartment())
            && dimension(rule.getCostCenter(), invoice.getCostCenter())
            && dimension(rule.getCategory(), invoice.getCategory())
            && dimension(rule.getVendorRisk(), invoice.getVendorRisk());
    }

    private boolean isActiveDelegate(Long delegatorId, Long delegateId) {
        if (delegateId == null) return false;
        LocalDate today = LocalDate.now();
        return delegationRepository
            .existsByDelegatorIdAndDelegateIdAndActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                delegatorId, delegateId, today, today);
    }

    private boolean currentUserHasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) return false;
        String expected = normalizeRole(role);
        return authentication.getAuthorities().stream()
            .map(authority -> normalizeRole(authority.getAuthority()))
            .anyMatch(expected::equals);
    }

    private InvoiceControlPolicy effectivePolicy(Long tenantId) {
        return policyRepository.findByTenantId(tenantId).orElseGet(() -> defaults(tenantId));
    }

    private InvoiceControlPolicy defaults(Long tenantId) {
        InvoiceControlPolicy policy = new InvoiceControlPolicy();
        policy.setTenantId(tenantId);
        return policy;
    }

    @SuppressWarnings("unchecked")
    private String firstLineCategory(Map<String, Object> purchaseOrder) {
        Object rawLines = purchaseOrder.get("lines");
        if (!(rawLines instanceof List<?> lines) || lines.isEmpty() || !(lines.getFirst() instanceof Map<?, ?> line)) {
            return null;
        }
        return stringValue(((Map<String, Object>) line).get("category"));
    }

    private String validPeriodStatus(String status) {
        String normalized = status == null || status.isBlank() ? "OPEN" : status.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("OPEN", "CLOSED", "LOCKED").contains(normalized)) {
            throw new RuntimeException("Accounting period status must be OPEN, CLOSED, or LOCKED");
        }
        return normalized;
    }

    private String normalizeRole(String value) {
        if (blank(value)) return null;
        return value.trim().toUpperCase(Locale.ROOT).replace("ROLE_", "").replace(' ', '_');
    }

    private String normalizeInvoiceNumber(String value) {
        return value == null ? "" : value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private int levenshtein(String left, String right) {
        int[] costs = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) costs[j] = j;
        for (int i = 1; i <= left.length(); i++) {
            costs[0] = i;
            int previous = i - 1;
            for (int j = 1; j <= right.length(); j++) {
                int current = costs[j];
                costs[j] = Math.min(Math.min(costs[j] + 1, costs[j - 1] + 1),
                    previous + (left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1));
                previous = current;
            }
        }
        return costs[right.length()];
    }

    private boolean dimension(String rule, String actual) {
        return blank(rule) || (actual != null && rule.equalsIgnoreCase(actual));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String trim(String value) {
        return blank(value) ? null : value.trim();
    }

    private String stringValue(Object value) {
        return value == null ? null : trim(value.toString());
    }
}
