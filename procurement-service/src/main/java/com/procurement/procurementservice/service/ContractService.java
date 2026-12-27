package com.procurement.procurementservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.procurementservice.domain.ContractStatus;
import com.procurement.procurementservice.dto.ContractAmendRequest;
import com.procurement.procurementservice.dto.ContractAmendmentResponse;
import com.procurement.procurementservice.dto.ContractLineRequest;
import com.procurement.procurementservice.dto.ContractLineResponse;
import com.procurement.procurementservice.dto.ContractRequest;
import com.procurement.procurementservice.dto.ContractResponse;
import com.procurement.procurementservice.dto.PurchaseOrderLineRequest;
import com.procurement.procurementservice.entity.Contract;
import com.procurement.procurementservice.entity.ContractAmendment;
import com.procurement.procurementservice.entity.ContractLine;
import com.procurement.procurementservice.infrastructure.client.VendorClient;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.ContractAmendmentRepository;
import com.procurement.procurementservice.repository.ContractLineRepository;
import com.procurement.procurementservice.repository.ContractRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ContractService {

    private final ContractRepository contractRepository;
    private final ContractLineRepository contractLineRepository;
    private final ContractAmendmentRepository amendmentRepository;
    private final VendorClient vendorClient;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<ContractResponse> list(String status) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<Contract> contracts = status != null && !status.isBlank()
            ? contractRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status.trim().toUpperCase())
            : contractRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return contracts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ContractResponse get(Long id) {
        return toResponse(require(id));
    }

    @Transactional
    public ContractResponse create(ContractRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String number = request.getContractNumber() != null && !request.getContractNumber().isBlank()
            ? request.getContractNumber().trim()
            : "CTR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (contractRepository.existsByTenantIdAndContractNumber(tenantId, number)) {
            throw new RuntimeException("Contract number already exists: " + number);
        }

        BigDecimal total = resolveTotalValue(request);
        Contract c = new Contract();
        c.setTenantId(tenantId);
        c.setContractNumber(number);
        c.setVendorId(request.getVendorId());
        c.setTitle(request.getTitle());
        c.setStatus(normalizeStatus(request.getStatus(), ContractStatus.DRAFT));
        c.setStartDate(request.getStartDate());
        c.setEndDate(request.getEndDate());
        c.setTotalValue(total);
        c.setRemainingValue(total);
        c.setCurrency(request.getCurrency() != null && !request.getCurrency().isBlank()
            ? request.getCurrency().trim().toUpperCase() : "USD");
        c.setCostCenter(request.getCostCenter());
        c.setGlAccount(request.getGlAccount());
        c.setSourceRfqId(request.getSourceRfqId());
        c.setNotes(request.getNotes());
        c.setAmendmentVersion(1);
        c.setRealizedSavings(BigDecimal.ZERO);
        c.setCreatedBy(userId);
        c.setCreatedAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        c = contractRepository.save(c);
        replaceLines(c, request.getLines());
        return toResponse(c);
    }

    @Transactional
    public ContractResponse update(Long id, ContractRequest request) {
        Contract c = require(id);
        if (!ContractStatus.DRAFT.equals(c.getStatus())) {
            throw new RuntimeException("Only DRAFT contracts can be edited directly — use amend for ACTIVE contracts");
        }
        c.setTitle(request.getTitle());
        c.setVendorId(request.getVendorId());
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            c.setStatus(normalizeStatus(request.getStatus(), c.getStatus()));
        }
        c.setStartDate(request.getStartDate());
        c.setEndDate(request.getEndDate());

        if (request.getLines() != null) {
            replaceLines(c, request.getLines());
            BigDecimal lineTotal = sumLineValues(request.getLines());
            c.setTotalValue(lineTotal);
            c.setRemainingValue(lineTotal);
        } else if (request.getTotalValue() != null) {
            c.setTotalValue(request.getTotalValue());
            c.setRemainingValue(request.getTotalValue());
        }

        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            c.setCurrency(request.getCurrency().trim().toUpperCase());
        }
        c.setCostCenter(request.getCostCenter());
        c.setGlAccount(request.getGlAccount());
        c.setSourceRfqId(request.getSourceRfqId());
        c.setNotes(request.getNotes());
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    /**
     * Amend an ACTIVE contract: snapshot current state, bump business version, apply safe deltas.
     */
    @Transactional
    @DistributedLock(key = "'contract:amend:' + #id", waitTime = 5, leaseTime = 30)
    public ContractResponse amend(Long id, ContractAmendRequest request, Long userId) {
        Contract c = require(id);
        if (!ContractStatus.ACTIVE.equals(c.getStatus())) {
            throw new RuntimeException("Only ACTIVE contracts can be amended (status=" + c.getStatus() + ")");
        }
        if (!StringUtils.hasText(request.getReason())) {
            throw new RuntimeException("Amendment reason is required");
        }

        ContractResponse before = toResponse(c);
        String snapshot;
        try {
            snapshot = objectMapper.writeValueAsString(before);
        } catch (Exception e) {
            throw new RuntimeException("Could not snapshot contract for amendment: " + e.getMessage());
        }

        int nextVersion = (c.getAmendmentVersion() != null ? c.getAmendmentVersion() : 1) + 1;

        if (StringUtils.hasText(request.getTitle())) {
            c.setTitle(request.getTitle().trim());
        }
        if (request.getStartDate() != null) {
            c.setStartDate(request.getStartDate());
        }
        if (request.getEndDate() != null) {
            c.setEndDate(request.getEndDate());
        }
        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            c.setCurrency(request.getCurrency().trim().toUpperCase());
        }
        if (request.getCostCenter() != null) {
            c.setCostCenter(request.getCostCenter());
        }
        if (request.getGlAccount() != null) {
            c.setGlAccount(request.getGlAccount());
        }
        if (request.getNotes() != null) {
            c.setNotes(request.getNotes());
        }

        if (request.getLines() != null) {
            mergeLinesSafely(c, request.getLines());
            BigDecimal lineTotal = sumPersistedLineValues(c.getId());
            BigDecimal consumed = c.getTotalValue().subtract(c.getRemainingValue());
            if (lineTotal.compareTo(consumed) < 0) {
                throw new RuntimeException("Amended line total cannot be less than already released amount (" + consumed + ")");
            }
            c.setTotalValue(lineTotal);
            c.setRemainingValue(lineTotal.subtract(consumed));
        } else if (request.getTotalValue() != null) {
            BigDecimal consumed = c.getTotalValue().subtract(c.getRemainingValue());
            if (request.getTotalValue().compareTo(consumed) < 0) {
                throw new RuntimeException("totalValue cannot be less than already released amount (" + consumed + ")");
            }
            c.setTotalValue(request.getTotalValue());
            c.setRemainingValue(request.getTotalValue().subtract(consumed));
        }

        c.setAmendmentVersion(nextVersion);
        c.setUpdatedAt(LocalDateTime.now());
        c = contractRepository.save(c);

        ContractAmendment amendment = new ContractAmendment();
        amendment.setTenantId(c.getTenantId());
        amendment.setContractId(c.getId());
        amendment.setAmendmentVersion(nextVersion);
        amendment.setReason(request.getReason().trim());
        amendment.setSnapshotJson(snapshot);
        amendment.setAmendedBy(userId);
        amendment.setAmendedAt(LocalDateTime.now());
        amendmentRepository.save(amendment);

        Map<String, Object> event = new HashMap<>();
        event.put("tenantId", c.getTenantId());
        event.put("contractId", c.getId());
        event.put("contractNumber", c.getContractNumber());
        event.put("amendmentVersion", nextVersion);
        event.put("reason", request.getReason().trim());
        event.put("amendedBy", userId);
        event.put("occurredAt", LocalDateTime.now().toString());
        outboxService.enqueue("contract.amended", String.valueOf(c.getId()), event);

        log.info("Contract {} amended to version {}", c.getContractNumber(), nextVersion);
        return toResponse(c);
    }

    @Transactional(readOnly = true)
    public List<ContractAmendmentResponse> listAmendments(Long contractId) {
        require(contractId);
        return amendmentRepository.findByContractIdOrderByAmendmentVersionDesc(contractId).stream()
            .map(a -> ContractAmendmentResponse.builder()
                .id(a.getId())
                .contractId(a.getContractId())
                .amendmentVersion(a.getAmendmentVersion())
                .reason(a.getReason())
                .snapshotJson(a.getSnapshotJson())
                .amendedBy(a.getAmendedBy())
                .amendedAt(a.getAmendedAt())
                .build())
            .toList();
    }

    @Transactional
    public ContractResponse activate(Long id) {
        Contract c = require(id);
        if (!ContractStatus.DRAFT.equals(c.getStatus()) && !ContractStatus.EXPIRED.equals(c.getStatus())) {
            throw new RuntimeException("Only DRAFT or EXPIRED contracts can be activated");
        }
        c.setStatus(ContractStatus.ACTIVE);
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    @Transactional
    public ContractResponse cancel(Long id) {
        Contract c = require(id);
        c.setStatus(ContractStatus.CANCELLED);
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    /** Validates and consumes remaining capacity for a release PO (value + optional line qty). */
    @Transactional
    @DistributedLock(key = "'contract:release:' + #contractId", waitTime = 5, leaseTime = 30)
    public Contract consumeForRelease(Long contractId, Long vendorId, BigDecimal amount,
                                      List<PurchaseOrderLineRequest> poLines) {
        Contract c = require(contractId);
        if (!ContractStatus.ACTIVE.equals(c.getStatus())) {
            throw new RuntimeException("Contract must be ACTIVE to create a release PO (status=" + c.getStatus() + ")");
        }
        LocalDate today = LocalDate.now();
        if (c.getStartDate() != null && today.isBefore(c.getStartDate())) {
            throw new RuntimeException("Contract has not started yet");
        }
        if (c.getEndDate() != null && today.isAfter(c.getEndDate())) {
            c.setStatus(ContractStatus.EXPIRED);
            contractRepository.save(c);
            throw new RuntimeException("Contract has expired");
        }
        if (!c.getVendorId().equals(vendorId)) {
            throw new RuntimeException("PO vendor must match the contract vendor");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Release amount must be positive");
        }
        if (c.getRemainingValue().compareTo(amount) < 0) {
            throw new RuntimeException("Release amount exceeds remaining contract value ("
                + c.getRemainingValue() + " " + c.getCurrency() + ")");
        }

        List<ContractLine> contractLines = contractLineRepository.findByContractIdOrderByLineNumberAsc(contractId);
        BigDecimal releaseSavings = BigDecimal.ZERO;
        if (!contractLines.isEmpty() && poLines != null && !poLines.isEmpty()) {
            for (PurchaseOrderLineRequest poLine : poLines) {
                if (poLine.getQuantity() == null || poLine.getQuantity() <= 0) continue;
                String code = poLine.getItemCode() != null ? poLine.getItemCode().trim() : "";
                ContractLine match = null;
                if (StringUtils.hasText(code)) {
                    match = contractLineRepository.findByContractIdAndItemCodeIgnoreCase(contractId, code).orElse(null);
                }
                if (match == null && StringUtils.hasText(poLine.getItemName())) {
                    match = contractLines.stream()
                        .filter(l -> poLine.getItemName().equalsIgnoreCase(l.getItemName()))
                        .findFirst().orElse(null);
                }
                if (match == null) {
                    throw new RuntimeException("PO line '" + (StringUtils.hasText(code) ? code : poLine.getItemName())
                        + "' is not on the contract catalog");
                }
                if (match.getRemainingQuantity() < poLine.getQuantity()) {
                    throw new RuntimeException("Insufficient remaining qty on contract line "
                        + match.getItemCode() + " (remaining " + match.getRemainingQuantity() + ")");
                }
                match.setRemainingQuantity(match.getRemainingQuantity() - poLine.getQuantity());
                contractLineRepository.save(match);
                releaseSavings = releaseSavings.add(lineSavings(
                    match.getBaselineUnitPrice(), match.getUnitPrice(), poLine.getQuantity()));
            }
        }

        c.setRemainingValue(c.getRemainingValue().subtract(amount));
        if (releaseSavings.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal realized = c.getRealizedSavings() != null ? c.getRealizedSavings() : BigDecimal.ZERO;
            c.setRealizedSavings(realized.add(releaseSavings).setScale(2, RoundingMode.HALF_UP));
        }
        c.setUpdatedAt(LocalDateTime.now());
        return contractRepository.save(c);
    }

    /** Convenience for callers that only pass amount. */
    @Transactional
    public Contract consumeForRelease(Long contractId, Long vendorId, BigDecimal amount) {
        return consumeForRelease(contractId, vendorId, amount, null);
    }

    @Transactional(readOnly = true)
    public List<ContractLine> linesForContract(Long contractId) {
        return contractLineRepository.findByContractIdOrderByLineNumberAsc(contractId);
    }

    private void replaceLines(Contract c, List<ContractLineRequest> lines) {
        contractLineRepository.deleteByContractId(c.getId());
        if (lines == null || lines.isEmpty()) return;
        int n = 1;
        for (ContractLineRequest req : lines) {
            ContractLine line = new ContractLine();
            applyLineFields(line, c, req, n++);
            line.setRemainingQuantity(req.getQuantity());
            contractLineRepository.save(line);
        }
    }

    /**
     * Upsert catalog lines while preserving released quantities (quantity − remaining).
     */
    private void mergeLinesSafely(Contract c, List<ContractLineRequest> requests) {
        List<ContractLine> existing = contractLineRepository.findByContractIdOrderByLineNumberAsc(c.getId());
        Map<Long, ContractLine> byId = new HashMap<>();
        for (ContractLine line : existing) {
            byId.put(line.getId(), line);
        }
        Set<Long> keepIds = new HashSet<>();
        int nextLineNumber = existing.stream()
            .map(ContractLine::getLineNumber)
            .filter(n -> n != null)
            .max(Integer::compareTo)
            .orElse(0) + 1;

        for (ContractLineRequest req : requests) {
            ContractLine line = null;
            if (req.getId() != null) {
                line = byId.get(req.getId());
                if (line == null) {
                    throw new RuntimeException("Contract line id " + req.getId() + " not found on this contract");
                }
            } else if (StringUtils.hasText(req.getItemCode())) {
                line = existing.stream()
                    .filter(l -> req.getItemCode().equalsIgnoreCase(l.getItemCode()))
                    .findFirst().orElse(null);
            }

            if (line != null) {
                int released = Math.max(0,
                    (line.getQuantity() != null ? line.getQuantity() : 0)
                        - (line.getRemainingQuantity() != null ? line.getRemainingQuantity() : 0));
                if (req.getQuantity() < released) {
                    throw new RuntimeException("Cannot reduce line '" + req.getItemName()
                        + "' below already released qty (" + released + ")");
                }
                line.setItemCode(req.getItemCode());
                line.setItemName(req.getItemName());
                line.setDescription(req.getDescription());
                line.setQuantity(req.getQuantity());
                line.setRemainingQuantity(req.getQuantity() - released);
                line.setUnit(StringUtils.hasText(req.getUnit()) ? req.getUnit() : "EA");
                line.setUnitPrice(req.getUnitPrice());
                line.setBaselineUnitPrice(req.getBaselineUnitPrice());
                line.setCategory(req.getCategory());
                if (req.getInventoryItemId() != null) {
                    line.setInventoryItemId(req.getInventoryItemId());
                }
                contractLineRepository.save(line);
                keepIds.add(line.getId());
            } else {
                ContractLine created = new ContractLine();
                applyLineFields(created, c, req, nextLineNumber++);
                created.setRemainingQuantity(req.getQuantity());
                created = contractLineRepository.save(created);
                keepIds.add(created.getId());
            }
        }

        for (ContractLine line : existing) {
            if (keepIds.contains(line.getId())) continue;
            int released = Math.max(0,
                (line.getQuantity() != null ? line.getQuantity() : 0)
                    - (line.getRemainingQuantity() != null ? line.getRemainingQuantity() : 0));
            if (released > 0) {
                throw new RuntimeException("Cannot remove line '" + line.getItemName()
                    + "' — " + released + " units already released");
            }
            contractLineRepository.delete(line);
        }
    }

    private void applyLineFields(ContractLine line, Contract c, ContractLineRequest req, int lineNumber) {
        line.setTenantId(c.getTenantId());
        line.setContractId(c.getId());
        line.setLineNumber(lineNumber);
        line.setItemCode(req.getItemCode());
        line.setItemName(req.getItemName());
        line.setDescription(req.getDescription());
        line.setQuantity(req.getQuantity());
        line.setUnit(StringUtils.hasText(req.getUnit()) ? req.getUnit() : "EA");
        line.setUnitPrice(req.getUnitPrice());
        line.setBaselineUnitPrice(req.getBaselineUnitPrice());
        line.setCategory(req.getCategory());
        line.setInventoryItemId(req.getInventoryItemId());
    }

    private BigDecimal resolveTotalValue(ContractRequest request) {
        if (request.getLines() != null && !request.getLines().isEmpty()) {
            return sumLineValues(request.getLines());
        }
        if (request.getTotalValue() == null || request.getTotalValue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("totalValue is required when contract has no line items");
        }
        return request.getTotalValue();
    }

    private BigDecimal sumLineValues(List<ContractLineRequest> lines) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ContractLineRequest l : lines) {
            if (l.getQuantity() == null || l.getUnitPrice() == null) continue;
            sum = sum.add(l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())));
        }
        if (sum.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Contract lines must sum to a positive total");
        }
        return sum;
    }

    private BigDecimal sumPersistedLineValues(Long contractId) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ContractLine line : contractLineRepository.findByContractIdOrderByLineNumberAsc(contractId)) {
            if (line.getQuantity() == null || line.getUnitPrice() == null) continue;
            sum = sum.add(line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
        }
        if (sum.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Contract lines must sum to a positive total");
        }
        return sum;
    }

    private BigDecimal lineSavings(BigDecimal baseline, BigDecimal unitPrice, int quantity) {
        if (baseline == null || unitPrice == null || quantity <= 0) return BigDecimal.ZERO;
        if (baseline.compareTo(unitPrice) <= 0) return BigDecimal.ZERO;
        return baseline.subtract(unitPrice)
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(2, RoundingMode.HALF_UP);
    }

    private Contract require(Long id) {
        return contractRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Contract not found"));
    }

    private String normalizeStatus(String status, String fallback) {
        if (status == null || status.isBlank()) return fallback;
        String s = status.trim().toUpperCase(Locale.ROOT);
        return switch (s) {
            case ContractStatus.DRAFT, ContractStatus.ACTIVE,
                 ContractStatus.EXPIRED, ContractStatus.CANCELLED -> s;
            default -> throw new RuntimeException("Invalid contract status: " + status);
        };
    }

    private ContractResponse toResponse(Contract c) {
        String vendorName = null;
        try {
            vendorName = vendorClient.getVendorName(c.getVendorId());
        } catch (Exception e) {
            log.warn("Could not resolve vendor name for contract {}: {}", c.getId(), e.getMessage());
        }
        List<ContractLineResponse> lines = new ArrayList<>();
        BigDecimal potential = BigDecimal.ZERO;
        for (ContractLine line : contractLineRepository.findByContractIdOrderByLineNumberAsc(c.getId())) {
            BigDecimal lineTotal = line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity()));
            BigDecimal linePotential = lineSavings(line.getBaselineUnitPrice(), line.getUnitPrice(), line.getQuantity());
            potential = potential.add(linePotential);
            lines.add(ContractLineResponse.builder()
                .id(line.getId())
                .lineNumber(line.getLineNumber())
                .itemCode(line.getItemCode())
                .itemName(line.getItemName())
                .description(line.getDescription())
                .quantity(line.getQuantity())
                .remainingQuantity(line.getRemainingQuantity())
                .unit(line.getUnit())
                .unitPrice(line.getUnitPrice())
                .baselineUnitPrice(line.getBaselineUnitPrice())
                .category(line.getCategory())
                .inventoryItemId(line.getInventoryItemId())
                .lineTotal(lineTotal)
                .potentialSavings(linePotential.compareTo(BigDecimal.ZERO) > 0 ? linePotential : null)
                .build());
        }
        return ContractResponse.builder()
            .id(c.getId())
            .contractNumber(c.getContractNumber())
            .vendorId(c.getVendorId())
            .vendorName(vendorName)
            .title(c.getTitle())
            .status(c.getStatus())
            .startDate(c.getStartDate())
            .endDate(c.getEndDate())
            .totalValue(c.getTotalValue())
            .remainingValue(c.getRemainingValue())
            .currency(c.getCurrency())
            .costCenter(c.getCostCenter())
            .glAccount(c.getGlAccount())
            .sourceRfqId(c.getSourceRfqId())
            .notes(c.getNotes())
            .amendmentVersion(c.getAmendmentVersion() != null ? c.getAmendmentVersion() : 1)
            .potentialSavings(potential)
            .realizedSavings(c.getRealizedSavings() != null ? c.getRealizedSavings() : BigDecimal.ZERO)
            .createdBy(c.getCreatedBy())
            .createdAt(c.getCreatedAt())
            .updatedAt(c.getUpdatedAt())
            .lines(lines)
            .build();
    }
}
