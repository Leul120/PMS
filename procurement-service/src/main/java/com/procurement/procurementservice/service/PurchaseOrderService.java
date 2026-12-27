package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.WorkflowEntityType;
import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.entity.ApprovalHistory;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseOrderLine;
import com.procurement.procurementservice.entity.PurchaseRequisition;
import com.procurement.procurementservice.entity.RequisitionItem;
import com.procurement.procurementservice.entity.RequisitionItemAllocation;
import com.procurement.procurementservice.event.POApprovedEvent;
import com.procurement.procurementservice.event.POLineEvent;
import com.procurement.procurementservice.infrastructure.client.RFQClient;
import com.procurement.procurementservice.infrastructure.client.VendorClient;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.ApprovalHistoryRepository;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import com.procurement.procurementservice.repository.PurchaseOrderSpecifications;
import com.procurement.procurementservice.repository.PurchaseRequisitionRepository;
import com.procurement.procurementservice.repository.RequisitionItemAllocationRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import com.procurement.procurementservice.workflow.PurchaseOrderStatus;
import com.procurement.procurementservice.workflow.RequisitionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PurchaseOrderService {

    private final PurchaseOrderRepository poRepository;
    private final PurchaseRequisitionRepository requisitionRepository;
    private final RequisitionItemAllocationRepository allocationRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final OutboxService outboxService;
    private final VendorClient vendorClient;
    private final RFQClient rfqClient;
    private final WorkflowEngineService workflowEngineService;
    private final ContractService contractService;
    private final DelegationService delegationService;
    private final BudgetService budgetService;
    private final PolicyService policyService;
    private final ErpExportService erpExportService;

    @Transactional
    @DistributedLock(key = "'po:create:' + (#request.contractId != null ? #request.contractId : #request.rfqId)", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse createPurchaseOrder(PurchaseOrderRequest request, Long userId) {
        boolean fromContract = request.getContractId() != null;
        boolean fromRfq = request.getRfqId() != null;
        if (fromContract == fromRfq) {
            throw new RuntimeException("Provide exactly one of contractId or rfqId");
        }

        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }

        PurchaseOrder po = new PurchaseOrder();
        po.setTenantId(tenantId);
        po.setVendorId(request.getVendorId());
        po.setTotalAmount(request.getTotalAmount());
        po.setStatus(PurchaseOrderStatus.DRAFT);
        po.setIssueDate(LocalDate.now());
        po.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
        po.setCreatedBy(userId);
        po.setDepartment(request.getDepartment());
        po.setCostCenter(request.getCostCenter());
        po.setGlAccount(request.getGlAccount());
        po.setCurrency(request.getCurrency() != null && !request.getCurrency().isBlank()
            ? request.getCurrency().trim().toUpperCase() : "USD");
        if (request.getRequisitionId() != null) {
            po.setRequisitionId(request.getRequisitionId());
        }
        if (request.getBidId() != null) {
            po.setBidId(request.getBidId());
        }

        if (fromContract) {
            var contract = contractService.consumeForRelease(
                request.getContractId(), request.getVendorId(), request.getTotalAmount(),
                request.getLines());
            po.setContractId(contract.getId());
            if (po.getCostCenter() == null) po.setCostCenter(contract.getCostCenter());
            if (po.getGlAccount() == null) po.setGlAccount(contract.getGlAccount());
            if (request.getCurrency() == null || request.getCurrency().isBlank()) {
                po.setCurrency(contract.getCurrency() != null ? contract.getCurrency() : "USD");
            }
        } else {
            if (poRepository.existsByRfqIdAndStatusNot(request.getRfqId(), PurchaseOrderStatus.REJECTED)) {
                throw new RuntimeException("A purchase order already exists for RFQ " + request.getRfqId());
            }

            Map<String, Object> rfq = rfqClient.getRFQById(request.getRfqId());
            if (rfq == null || rfq.isEmpty()) {
                throw new RuntimeException("RFQ not found: " + request.getRfqId());
            }
            Object rfqStatus = rfq.get("status");
            if (rfqStatus == null || !"Awarded".equalsIgnoreCase(rfqStatus.toString())) {
                throw new RuntimeException("Purchase order can only be created from an awarded RFQ (current status: " + rfqStatus + ")");
            }

            Map<String, Object> winningBid = rfqClient.getWinningBid(request.getRfqId());
            if (winningBid == null || winningBid.isEmpty()) {
                throw new RuntimeException("Could not verify winning bid for RFQ " + request.getRfqId());
            }
            Object winningVendorId = winningBid.get("vendorId");
            if (winningVendorId != null && !winningVendorId.toString().equals(String.valueOf(request.getVendorId()))) {
                throw new RuntimeException("Vendor does not match the awarded bid for this RFQ");
            }
            Object winningAmount = winningBid.get("bidAmount");
            if (winningAmount != null && request.getTotalAmount().compareTo(new BigDecimal(winningAmount.toString())) != 0) {
                throw new RuntimeException("PO amount must match the awarded bid amount");
            }

            po.setRfqId(request.getRfqId());
            Object requisitionId = rfq.get("requisitionId");
            if (requisitionId != null && po.getRequisitionId() == null) {
                po.setRequisitionId(Long.parseLong(requisitionId.toString()));
            }
            if (po.getBidId() == null && winningBid.get("bidId") != null) {
                po.setBidId(Long.parseLong(winningBid.get("bidId").toString()));
            }
        }

        String lineCategory = request.getLines() != null && !request.getLines().isEmpty()
            ? request.getLines().get(0).getCategory() : null;
        assertVendorEligible(request.getVendorId());
        policyService.evaluate(tenantId, request.getTotalAmount(), po.getDepartment(), lineCategory,
            po.getCostCenter(), request.getVendorId(), fromContract);

        if (workflowEngineService.isPoAutoApproved(tenantId, request.getTotalAmount())) {
            po.setStatus(PurchaseOrderStatus.APPROVED);
            po.setApprovedBy(userId);
            po.setApprovalDate(LocalDate.now());
            po.setCurrentApprovalLevel(1);
            log.info("PO auto-approved per tenant workflow: amount={}", request.getTotalAmount());
        } else {
            po.setStatus(PurchaseOrderStatus.PENDING_APPROVAL);
            po.setCurrentApprovalLevel(1);
            po.setPendingSince(LocalDateTime.now());
        }

        PurchaseOrder savedPO = poRepository.save(po);
        log.info("Purchase Order created: {} (source={})", savedPO.getPoId(),
            fromContract ? "contract:" + request.getContractId() : "rfq:" + request.getRfqId());

        if (request.getLines() != null && !request.getLines().isEmpty()) {
            savedPO.setLines(buildLinesFromRequest(request.getLines(), savedPO, tenantId));
            savedPO = poRepository.save(savedPO);
        } else if (savedPO.getRequisitionId() != null) {
            copyLinesFromRequisition(savedPO, tenantId);
            savedPO = poRepository.save(savedPO);
        }

        if (savedPO.getRequisitionId() != null) {
            markRequisitionConverted(savedPO.getRequisitionId());
        }

        if (PurchaseOrderStatus.APPROVED.equals(savedPO.getStatus())) {
            budgetService.commit(savedPO.getTenantId(), savedPO.getDepartment(), savedPO.getCostCenter(),
                savedPO.getTotalAmount(), savedPO.getCurrency(), false);
            publishApprovedEvent(savedPO);
            publishSpendCommitted(savedPO);
            erpExportService.enqueueOnApprove(savedPO);
        } else if (PurchaseOrderStatus.PENDING_APPROVAL.equals(savedPO.getStatus())) {
            publishApprovalPendingEvent(savedPO);
        }

        return mapToResponse(savedPO);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PurchaseOrderResponse> getAllPurchaseOrders(
            int page,
            int size,
            String search,
            String status,
            String statuses,
            List<Long> vendorIds,
            String sort) {
        Specification<PurchaseOrder> searchSpec = PurchaseOrderSpecifications.combine(
            search, status, statuses, vendorIds);
        Specification<PurchaseOrder> spec = searchSpec;
        if (vendorIds != null && !vendorIds.isEmpty() && searchSpec != null) {
            Specification<PurchaseOrder> vendorSpec = PurchaseOrderSpecifications.withVendorIds(vendorIds);
            Specification<PurchaseOrder> textSpec = PurchaseOrderSpecifications.withSearch(search);
            Specification<PurchaseOrder> statusSpec = Specification.where(PurchaseOrderSpecifications.withStatus(status))
                .and(PurchaseOrderSpecifications.withStatuses(statuses));
            spec = Specification.where(statusSpec)
                .and(Specification.where(textSpec).or(vendorSpec));
        }
        Page<PurchaseOrder> poPage = poRepository.findAll(
            spec, PageRequest.of(page, size, resolvePoSort(sort)));
        List<PurchaseOrder> orders = poPage.getContent();
        List<Long> resolvedVendorIds = orders.stream()
            .map(PurchaseOrder::getVendorId).filter(id -> id != null)
            .distinct().collect(Collectors.toList());
        Map<Long, String> vendorNames = vendorClient.getVendorNamesBatch(resolvedVendorIds);
        List<PurchaseOrderResponse> content = orders.stream()
            .map(po -> mapToResponse(po, vendorNames)).collect(Collectors.toList());
        return PagedResponse.<PurchaseOrderResponse>builder()
            .content(content).page(poPage.getNumber()).size(poPage.getSize())
            .totalElements(poPage.getTotalElements()).totalPages(poPage.getTotalPages())
            .last(poPage.isLast()).build();
    }

    private Sort resolvePoSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "poId");
        }
        return switch (sort) {
            case "amount-asc" -> Sort.by(Sort.Direction.ASC, "totalAmount");
            case "amount-desc" -> Sort.by(Sort.Direction.DESC, "totalAmount");
            case "date-asc" -> Sort.by(Sort.Direction.ASC, "issueDate");
            case "date-desc" -> Sort.by(Sort.Direction.DESC, "issueDate");
            case "id-asc" -> Sort.by(Sort.Direction.ASC, "poId");
            default -> Sort.by(Sort.Direction.DESC, "poId");
        };
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getPurchaseOrder(Long poId) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));
        return mapToResponse(po);
    }

    @Transactional
    @DistributedLock(key = "'po:approve:' + #poId", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse approvePurchaseOrder(
            Long poId, Long approverId, String approverRole, String comments) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        if (!PurchaseOrderStatus.PENDING_APPROVAL.equals(po.getStatus())) {
            throw new RuntimeException("PO is not pending approval");
        }

        Long tenantId = po.getTenantId();
        int currentLevel = po.getCurrentApprovalLevel() != null && po.getCurrentApprovalLevel() > 0
            ? po.getCurrentApprovalLevel() : 1;

        Set<String> approvedRoles = approvalHistoryRepository
            .findByPurchaseOrderPoIdOrderByApprovedAtAsc(poId).stream()
            .filter(h -> "APPROVED".equalsIgnoreCase(h.getDecision()))
            .map(h -> h.getApproverRole() != null ? h.getApproverRole().toUpperCase() : "")
            .filter(r -> !r.isBlank())
            .collect(Collectors.toCollection(HashSet::new));
        Set<String> pendingParallel = workflowEngineService.isParallel(tenantId, WorkflowEntityType.PURCHASE_ORDER)
            ? workflowEngineService.pendingParallelRoles(
                tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount(), approvedRoles)
            : null;

        if (!workflowEngineService.canApprove(tenantId, WorkflowEntityType.PURCHASE_ORDER,
                po.getTotalAmount(), currentLevel, approverRole, approverId, pendingParallel)) {
            WorkflowContextDto ctx = workflowEngineService.buildContext(
                tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount(), currentLevel, pendingParallel);
            throw new RuntimeException("Approver role '" + approverRole +
                "' cannot approve a PO of $" + po.getTotalAmount()
                + (ctx.getRequiredApproverRole() != null
                    ? " — requires " + ctx.getRequiredApproverRole()
                    : ""));
        }

        if (approvalHistoryRepository.existsByPurchaseOrderPoIdAndApproverIdAndApprovalLevel(
                poId, approverId, currentLevel)) {
            throw new RuntimeException("You have already submitted a decision for this approval level");
        }

        String historyRole = resolveActingRole(tenantId, approverId, approverRole,
            WorkflowEntityType.PURCHASE_ORDER, pendingParallel, currentLevel, po.getTotalAmount());
        recordPoHistory(po, approverId, historyRole, currentLevel, "APPROVED", comments);

        if (workflowEngineService.isParallel(tenantId, WorkflowEntityType.PURCHASE_ORDER)) {
            approvedRoles.add(historyRole.toUpperCase());
            Set<String> stillPending = workflowEngineService.pendingParallelRoles(
                tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount(), approvedRoles);
            if (stillPending.isEmpty()) {
                po.setStatus(PurchaseOrderStatus.APPROVED);
                po.setApprovedBy(approverId);
                po.setApprovalDate(LocalDate.now());
            }
        } else if (workflowEngineService.isSequential(tenantId, WorkflowEntityType.PURCHASE_ORDER)) {
            int requiredLevel = workflowEngineService.requiredMaxLevel(
                tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount());
            if (currentLevel >= requiredLevel) {
                po.setStatus(PurchaseOrderStatus.APPROVED);
                po.setApprovedBy(approverId);
                po.setApprovalDate(LocalDate.now());
            } else {
                po.setCurrentApprovalLevel(currentLevel + 1);
                log.info("PO {} advanced to approval level {} by {} ({})",
                    poId, currentLevel + 1, approverId, approverRole);
            }
        } else {
            po.setStatus(PurchaseOrderStatus.APPROVED);
            po.setApprovedBy(approverId);
            po.setApprovalDate(LocalDate.now());
        }

        PurchaseOrder approvedPO = poRepository.save(po);
        log.info("Purchase Order {} decision at level {} by {}", poId, currentLevel, approverId);

        if (PurchaseOrderStatus.APPROVED.equals(approvedPO.getStatus())) {
            budgetService.commit(approvedPO.getTenantId(), null, approvedPO.getCostCenter(),
                approvedPO.getTotalAmount(), approvedPO.getCurrency(), false);
            publishApprovedEvent(approvedPO);
            publishSpendCommitted(approvedPO);
            erpExportService.enqueueOnApprove(approvedPO);
        } else if (PurchaseOrderStatus.PENDING_APPROVAL.equals(approvedPO.getStatus())) {
            if (approvedPO.getPendingSince() == null) {
                approvedPO.setPendingSince(LocalDateTime.now());
                poRepository.save(approvedPO);
            }
            publishApprovalPendingEvent(approvedPO);
        }

        return mapToResponse(approvedPO);
    }

    @Transactional
    @DistributedLock(key = "'po:ack:' + #poId", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse acknowledgePurchaseOrder(Long poId, Long vendorUserId, Long callerVendorId) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));
        if (callerVendorId == null || !callerVendorId.equals(po.getVendorId())) {
            throw new RuntimeException("Only the PO vendor can acknowledge this order");
        }
        PurchaseOrderStatus.validateTransition(po.getStatus(), PurchaseOrderStatus.ACKNOWLEDGED);
        po.setStatus(PurchaseOrderStatus.ACKNOWLEDGED);
        po.setAcknowledgedAt(LocalDate.now());
        po.setAcknowledgedBy(vendorUserId);
        PurchaseOrder saved = poRepository.save(po);
        publishDomainEvent("po.acknowledged", saved, Map.of(
            "acknowledgedBy", vendorUserId,
            "vendorId", po.getVendorId()
        ));
        return mapToResponse(saved);
    }

    private String resolveActingRole(Long tenantId, Long userId, String callerRole, String entityType,
                                     Set<String> pendingParallel, int level, BigDecimal amount) {
        if (pendingParallel != null && !pendingParallel.isEmpty()) {
            if (pendingParallel.stream().anyMatch(r -> r.equalsIgnoreCase(callerRole))) {
                return callerRole.toUpperCase();
            }
            for (String role : pendingParallel) {
                if (delegationService.canActAsRole(tenantId, userId, role, entityType)) {
                    return role.toUpperCase();
                }
            }
            return pendingParallel.iterator().next().toUpperCase();
        }
        if (workflowEngineService.isSequential(tenantId, entityType)) {
            String required = workflowEngineService.requiredRoleForLevel(tenantId, entityType, amount, level);
            return required != null ? required.toUpperCase() : (callerRole != null ? callerRole.toUpperCase() : "UNKNOWN");
        }
        String required = workflowEngineService.requiredTierApproverRole(tenantId, entityType, amount);
        return required != null ? required.toUpperCase() : (callerRole != null ? callerRole.toUpperCase() : "UNKNOWN");
    }

    @Transactional
    @DistributedLock(key = "'po:approve:' + #poId", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse rejectPurchaseOrder(
            Long poId, Long rejectorId, String rejectorRole, String comments) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        PurchaseOrderStatus.validateTransition(po.getStatus(), PurchaseOrderStatus.REJECTED);
        int level = po.getCurrentApprovalLevel() != null && po.getCurrentApprovalLevel() > 0
            ? po.getCurrentApprovalLevel() : 1;
        recordPoHistory(po, rejectorId, rejectorRole, level, "REJECTED", comments);

        po.setStatus(PurchaseOrderStatus.REJECTED);
        po.setApprovedBy(rejectorId);
        PurchaseOrder rejectedPO = poRepository.save(po);
        log.info("Purchase Order rejected: {} by user: {}", poId, rejectorId);

        publishDomainEvent("po.rejected", rejectedPO, Map.of(
            "rejectedBy", rejectorId,
            "comments", comments != null ? comments : "",
            "approvalLevel", level
        ));
        return mapToResponse(rejectedPO);
    }

    @Transactional
    @DistributedLock(key = "'po:status:' + #poId", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse updateStatus(Long poId, String status, Long userId) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        String normalized = PurchaseOrderStatus.normalize(status);
        PurchaseOrderStatus.validateTransition(po.getStatus(), normalized);

        String previous = po.getStatus();
        po.setStatus(normalized);
        PurchaseOrder updatedPO = poRepository.save(po);
        log.info("Purchase Order status updated: {} to {}", poId, normalized);

        if (PurchaseOrderStatus.CANCELLED.equals(normalized)) {
            publishDomainEvent("po.cancelled", updatedPO, Map.of(
                "cancelledBy", userId != null ? userId : 0L,
                "previousStatus", previous
            ));
        } else if (PurchaseOrderStatus.ISSUED.equals(normalized)
                || PurchaseOrderStatus.DELIVERED.equals(normalized)
                || PurchaseOrderStatus.CLOSED.equals(normalized)) {
            publishDomainEvent("po.amended", updatedPO, Map.of(
                "amendedBy", userId != null ? userId : 0L,
                "previousStatus", previous,
                "newStatus", normalized
            ));
        }

        return mapToResponse(updatedPO);
    }

    @Transactional
    @DistributedLock(key = "'po:update:' + #poId", waitTime = 5, leaseTime = 30)
    public PurchaseOrderResponse updatePurchaseOrder(Long poId, PurchaseOrderRequest request) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        boolean financialFieldChanging = request.getVendorId() != null || request.getTotalAmount() != null;
        if (financialFieldChanging && List.of(
                PurchaseOrderStatus.APPROVED,
                PurchaseOrderStatus.ISSUED,
                PurchaseOrderStatus.DELIVERED,
                PurchaseOrderStatus.CLOSED,
                PurchaseOrderStatus.REJECTED,
                PurchaseOrderStatus.CANCELLED).contains(po.getStatus())) {
            throw new RuntimeException(
                "Cannot modify financial details of a " + po.getStatus() + " Purchase Order");
        }

        boolean amended = false;
        if (request.getVendorId() != null && !request.getVendorId().equals(po.getVendorId())) {
            po.setVendorId(request.getVendorId());
            amended = true;
        }
        if (request.getTotalAmount() != null && request.getTotalAmount().compareTo(po.getTotalAmount()) != 0) {
            po.setTotalAmount(request.getTotalAmount());
            amended = true;
        }
        if (request.getExpectedDeliveryDate() != null) {
            po.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
            amended = true;
        }

        PurchaseOrder updatedPO = poRepository.save(po);
        log.info("Purchase Order updated: {}", poId);
        if (amended) {
            publishDomainEvent("po.amended", updatedPO, Map.of("changeType", "FIELD_UPDATE"));
        }
        return mapToResponse(updatedPO);
    }

    private void markRequisitionConverted(Long requisitionId) {
        try {
            PurchaseRequisition requisition = requisitionRepository.findById(requisitionId).orElse(null);
            if (requisition == null) return;
            if (!RequisitionStatus.APPROVED.equals(requisition.getStatus())) return;

            boolean fullySourced = requisition.getItems() != null
                && !requisition.getItems().isEmpty()
                && requisition.getItems().stream().allMatch(item -> {
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    int alloc = item.getAllocatedQuantity() != null ? item.getAllocatedQuantity() : 0;
                    return qty <= 0 || alloc >= qty;
                });
            // Whole-PR convert only when every line is fully allocated (multi-PO / multi-RFQ splits stay APPROVED).
            if (!fullySourced) {
                // No allocations yet (legacy whole-PR → PO): treat as fully converted.
                boolean anyAllocated = requisition.getItems() != null && requisition.getItems().stream()
                    .anyMatch(i -> i.getAllocatedQuantity() != null && i.getAllocatedQuantity() > 0);
                if (anyAllocated) {
                    log.info("Requisition {} remains APPROVED — open quantity still available for further splits",
                        requisitionId);
                    return;
                }
            }

            RequisitionStatus.validateTransition(requisition.getStatus(), RequisitionStatus.CONVERTED_TO_PO);
            requisition.setStatus(RequisitionStatus.CONVERTED_TO_PO);
            requisition.setUpdatedAt(LocalDateTime.now());
            requisitionRepository.save(requisition);
        } catch (Exception e) {
            log.warn("Could not mark requisition {} as CONVERTED_TO_PO: {}", requisitionId, e.getMessage());
        }
    }

    private void recordPoHistory(PurchaseOrder po, Long actorId, String role, int level,
                                 String decision, String comments) {
        ApprovalHistory history = new ApprovalHistory();
        history.setTenantId(po.getTenantId());
        history.setPurchaseOrder(po);
        history.setApproverId(actorId);
        history.setApproverRole(role);
        history.setApprovalLevel(level);
        history.setDecision(decision);
        history.setComments(comments);
        history.setApprovedAt(LocalDateTime.now());
        approvalHistoryRepository.save(history);
    }

    private List<PurchaseOrderLine> buildLinesFromRequest(List<PurchaseOrderLineRequest> lineRequests, PurchaseOrder po, Long tenantId) {
        List<PurchaseOrderLine> lines = new ArrayList<>();
        int lineNumber = 1;
        for (PurchaseOrderLineRequest lineReq : lineRequests) {
            PurchaseOrderLine line = new PurchaseOrderLine();
            line.setTenantId(tenantId);
            line.setPo(po);
            line.setItemCode(lineReq.getItemCode());
            line.setItemName(lineReq.getItemName());
            line.setDescription(lineReq.getDescription());
            line.setQuantity(lineReq.getQuantity());
            line.setReceivedQuantity(0);
            line.setUnit(lineReq.getUnit());
            line.setUnitPrice(lineReq.getUnitPrice());
            line.setCategory(lineReq.getCategory());
            line.setLineNumber(lineNumber++);
            line.setInventoryItemId(lineReq.getInventoryItemId());
            lines.add(line);
        }
        return lines;
    }

    private void copyLinesFromRequisition(PurchaseOrder po, Long tenantId) {
        try {
            PurchaseRequisition requisition = requisitionRepository.findById(po.getRequisitionId()).orElse(null);
            if (requisition == null || requisition.getItems() == null || requisition.getItems().isEmpty()) {
                return;
            }
            if (po.getDepartment() == null) po.setDepartment(requisition.getDepartment());
            if (po.getCostCenter() == null) po.setCostCenter(requisition.getCostCenter());
            if (po.getGlAccount() == null) po.setGlAccount(requisition.getGlAccount());
            Map<Long, RequisitionItem> itemsById = requisition.getItems().stream()
                .collect(Collectors.toMap(RequisitionItem::getItemId, i -> i));

            List<PurchaseOrderLine> lines = new ArrayList<>();
            int lineNumber = 1;

            if (po.getRfqId() != null) {
                List<RequisitionItemAllocation> allocs =
                    allocationRepository.findByRequisitionIdAndRfqId(po.getRequisitionId(), po.getRfqId());
                if (!allocs.isEmpty()) {
                    for (RequisitionItemAllocation alloc : allocs) {
                        RequisitionItem item = itemsById.get(alloc.getRequisitionItemId());
                        if (item == null) continue;
                        PurchaseOrderLine line = new PurchaseOrderLine();
                        line.setTenantId(tenantId);
                        line.setPo(po);
                        line.setItemCode(item.getItemCode());
                        line.setItemName(item.getItemName());
                        line.setDescription(item.getDescription());
                        line.setQuantity(alloc.getQuantityAllocated());
                        line.setReceivedQuantity(0);
                        line.setUnit(item.getUnit());
                        line.setUnitPrice(item.getEstimatedUnitPrice());
                        line.setCategory(item.getCategory());
                        line.setLineNumber(lineNumber++);
                        line.setInventoryItemId(item.getInventoryItemId());
                        lines.add(line);
                    }
                    po.setLines(lines);
                    return;
                }
            }

            for (RequisitionItem item : requisition.getItems()) {
                PurchaseOrderLine line = new PurchaseOrderLine();
                line.setTenantId(tenantId);
                line.setPo(po);
                line.setItemCode(item.getItemCode());
                line.setItemName(item.getItemName());
                line.setDescription(item.getDescription());
                line.setQuantity(item.getQuantity());
                line.setReceivedQuantity(0);
                line.setUnit(item.getUnit());
                line.setUnitPrice(item.getEstimatedUnitPrice());
                line.setCategory(item.getCategory());
                line.setLineNumber(lineNumber++);
                line.setInventoryItemId(item.getInventoryItemId());
                lines.add(line);
            }
            po.setLines(lines);
        } catch (Exception e) {
            log.warn("Could not copy lines from requisition {} to PO {}: {}", po.getRequisitionId(), po.getPoId(), e.getMessage());
        }
    }

    private void publishApprovedEvent(PurchaseOrder po) {
        String vendorEmail = null;
        String vendorName = null;
        try {
            Map<String, Object> vendorData = vendorClient.getVendorById(po.getVendorId());
            if (vendorData != null) {
                vendorEmail = (String) vendorData.get("email");
                vendorName = (String) vendorData.get("companyName");
            }
        } catch (Exception e) {
            log.warn("Could not fetch vendor email for PO {}: {}", po.getPoId(), e.getMessage());
        }
        List<POLineEvent> lineEvents = po.getLines() != null ? po.getLines().stream()
            .map(line -> POLineEvent.builder()
                .itemCode(line.getItemCode())
                .itemName(line.getItemName())
                .quantity(line.getQuantity())
                .unit(line.getUnit())
                .unitPrice(line.getUnitPrice())
                .category(line.getCategory())
                .build())
            .collect(Collectors.toList()) : List.of();
        POApprovedEvent event = POApprovedEvent.builder()
            .tenantId(po.getTenantId())
            .poId(po.getPoId())
            .rfqId(po.getRfqId())
            .requisitionId(po.getRequisitionId())
            .vendorId(po.getVendorId())
            .totalAmount(po.getTotalAmount())
            .approvedBy(po.getApprovedBy())
            .approvedAt(LocalDateTime.now())
            .vendorEmail(vendorEmail)
            .vendorName(vendorName)
            .lines(lineEvents)
            .build();

        outboxService.enqueue("po.approved", String.valueOf(po.getPoId()), event);
        log.info("PO Approved event enqueued: {}", po.getPoId());
    }

    private void publishApprovalPendingEvent(PurchaseOrder po) {
        Map<String, Object> event = new java.util.HashMap<>();
        event.put("tenantId", po.getTenantId());
        event.put("poId", po.getPoId());
        event.put("rfqId", po.getRfqId() != null ? po.getRfqId() : 0L);
        event.put("vendorId", po.getVendorId() != null ? po.getVendorId() : 0L);
        event.put("totalAmount", po.getTotalAmount());
        event.put("createdBy", po.getCreatedBy() != null ? po.getCreatedBy() : 0L);
        event.put("requestedBy", po.getCreatedBy() != null ? po.getCreatedBy() : 0L);
        event.put("currentApprovalLevel", po.getCurrentApprovalLevel() != null ? po.getCurrentApprovalLevel() : 1);
        event.put("createdAt", LocalDateTime.now().toString());
        outboxService.enqueue("approval.pending", String.valueOf(po.getPoId()), event);
        log.info("Approval Pending event enqueued for PO: {}", po.getPoId());
    }

    private void publishSpendCommitted(PurchaseOrder po) {
        Map<String, Object> event = new java.util.HashMap<>();
        event.put("tenantId", po.getTenantId());
        event.put("poId", po.getPoId());
        event.put("requisitionId", po.getRequisitionId());
        event.put("contractId", po.getContractId());
        event.put("vendorId", po.getVendorId());
        event.put("amount", po.getTotalAmount());
        event.put("currency", po.getCurrency() != null ? po.getCurrency() : "USD");
        event.put("costCenter", po.getCostCenter());
        event.put("glAccount", po.getGlAccount());
        event.put("occurredAt", LocalDateTime.now().toString());
        outboxService.enqueue("spend.committed", String.valueOf(po.getPoId()), event);
    }

    private void publishDomainEvent(String topic, PurchaseOrder po, Map<String, Object> extra) {
        Map<String, Object> event = new java.util.HashMap<>();
        event.put("tenantId", po.getTenantId());
        event.put("poId", po.getPoId());
        event.put("rfqId", po.getRfqId() != null ? po.getRfqId() : 0L);
        event.put("vendorId", po.getVendorId() != null ? po.getVendorId() : 0L);
        event.put("totalAmount", po.getTotalAmount());
        event.put("status", po.getStatus());
        event.put("occurredAt", LocalDateTime.now().toString());
        if (extra != null) event.putAll(extra);
        outboxService.enqueue(topic, String.valueOf(po.getPoId()), event);
    }

    private PurchaseOrderResponse mapToResponse(PurchaseOrder po) {
        String vendorName = vendorClient.getVendorName(po.getVendorId());
        return buildResponse(po, vendorName);
    }

    private PurchaseOrderResponse mapToResponse(PurchaseOrder po, Map<Long, String> vendorNames) {
        String vendorName = vendorNames.getOrDefault(po.getVendorId(), "Vendor #" + po.getVendorId());
        return buildResponse(po, vendorName);
    }

    private PurchaseOrderResponse buildResponse(PurchaseOrder po, String vendorName) {
        Long tenantId = po.getTenantId();
        WorkflowContextDto workflowContext = null;
        String requiredApproverRole = null;
        if (PurchaseOrderStatus.PENDING_APPROVAL.equals(po.getStatus())) {
            int level = po.getCurrentApprovalLevel() != null && po.getCurrentApprovalLevel() > 0
                ? po.getCurrentApprovalLevel() : 1;
            Set<String> approvedRoles = approvalHistoryRepository
                .findByPurchaseOrderPoIdOrderByApprovedAtAsc(po.getPoId()).stream()
                .filter(h -> "APPROVED".equalsIgnoreCase(h.getDecision()))
                .map(h -> h.getApproverRole() != null ? h.getApproverRole().toUpperCase() : "")
                .filter(r -> !r.isBlank())
                .collect(Collectors.toCollection(HashSet::new));
            Set<String> pending = workflowEngineService.isParallel(tenantId, WorkflowEntityType.PURCHASE_ORDER)
                ? workflowEngineService.pendingParallelRoles(
                    tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount(), approvedRoles)
                : null;
            workflowContext = workflowEngineService.buildContext(
                tenantId, WorkflowEntityType.PURCHASE_ORDER, po.getTotalAmount(), level, pending);
            requiredApproverRole = workflowContext.getRequiredApproverRole();
        }
        String poNumber = "PO-" + String.format("%06d", po.getPoId());
        List<PurchaseOrderLineResponse> lines = po.getLines() != null ? po.getLines().stream()
            .map(line -> PurchaseOrderLineResponse.builder()
                .lineId(line.getLineId())
                .itemCode(line.getItemCode())
                .itemName(line.getItemName())
                .description(line.getDescription())
                .quantity(line.getQuantity())
                .receivedQuantity(line.getReceivedQuantity() != null ? line.getReceivedQuantity() : 0)
                .unit(line.getUnit())
                .unitPrice(line.getUnitPrice())
                .category(line.getCategory())
                .lineNumber(line.getLineNumber())
                .inventoryItemId(line.getInventoryItemId())
                .remainingReceiptQuantity(Math.max(0, (line.getQuantity() != null ? line.getQuantity() : 0)
                    - (line.getReceivedQuantity() != null ? line.getReceivedQuantity() : 0)))
                .lineTotal((line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO)
                    .multiply(BigDecimal.valueOf(line.getQuantity() != null ? line.getQuantity() : 0)))
                .remainingReceiptValue((line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO)
                    .multiply(BigDecimal.valueOf(Math.max(0, (line.getQuantity() != null ? line.getQuantity() : 0)
                        - (line.getReceivedQuantity() != null ? line.getReceivedQuantity() : 0)))))
                .build())
            .collect(Collectors.toList()) : List.of();
        int orderedQty = lines.stream().mapToInt(l -> l.getQuantity() != null ? l.getQuantity() : 0).sum();
        int receivedQty = lines.stream().mapToInt(l -> l.getReceivedQuantity() != null ? l.getReceivedQuantity() : 0).sum();
        List<ApprovalHistoryResponse> history = approvalHistoryRepository
            .findByPurchaseOrderPoIdOrderByApprovedAtAsc(po.getPoId()).stream()
            .map(hist -> ApprovalHistoryResponse.builder()
                .approvalId(hist.getApprovalId())
                .approverId(hist.getApproverId())
                .approverRole(hist.getApproverRole())
                .approvalLevel(hist.getApprovalLevel())
                .decision(hist.getDecision())
                .comments(hist.getComments())
                .approvedAt(hist.getApprovedAt())
                .build())
            .collect(Collectors.toList());
        return PurchaseOrderResponse.builder()
            .poId(po.getPoId())
            .id(po.getPoId())
            .poNumber(poNumber)
            .rfqId(po.getRfqId())
            .contractId(po.getContractId())
            .requisitionId(po.getRequisitionId())
            .bidId(po.getBidId())
            .department(po.getDepartment())
            .vendorId(po.getVendorId())
            .vendorName(vendorName)
            .totalAmount(po.getTotalAmount())
            .managerId(po.getManagerId())
            .status(po.getStatus())
            .issueDate(po.getIssueDate())
            .createdAt(po.getIssueDate())
            .expectedDeliveryDate(po.getExpectedDeliveryDate())
            .deliveryDate(po.getExpectedDeliveryDate())
            .approvedBy(po.getApprovedBy())
            .approvalDate(po.getApprovalDate())
            .costCenter(po.getCostCenter())
            .glAccount(po.getGlAccount())
            .currency(po.getCurrency())
            .acknowledgedAt(po.getAcknowledgedAt())
            .acknowledgedBy(po.getAcknowledgedBy())
            .currentApprovalLevel(po.getCurrentApprovalLevel())
            .requiredApproverRole(requiredApproverRole)
            .workflowContext(workflowContext)
            .lines(lines)
            .orderedQuantity(orderedQty)
            .receivedQuantity(receivedQty)
            .approvalHistory(history)
            .build();
    }

    /**
     * Blocks PO creation when the vendor is inactive/suspended or not verified.
     * Fail-open when vendor-service is unreachable (fallback map has no complianceStatus).
     */
    private void assertVendorEligible(Long vendorId) {
        if (vendorId == null) {
            throw new RuntimeException("Vendor is required for a purchase order");
        }
        Map<String, Object> vendor;
        try {
            vendor = vendorClient.getVendorById(vendorId);
        } catch (Exception e) {
            log.warn("Vendor eligibility check skipped for {}: {}", vendorId, e.getMessage());
            return;
        }
        if (vendor == null || !vendor.containsKey("complianceStatus")) {
            log.warn("Vendor eligibility unknown for {} — allowing create", vendorId);
            return;
        }
        String status = String.valueOf(vendor.get("complianceStatus"));
        String upper = status.toUpperCase();
        if (upper.contains("INACTIVE") || upper.contains("SUSPEND") || upper.contains("SANCTION")) {
            throw new RuntimeException(
                "Vendor is not eligible for purchase orders (status: " + status + ")");
        }
        if (!"Verified".equalsIgnoreCase(status)
                && !upper.contains("VERIFIED")
                && !upper.equals("ACTIVE")) {
            throw new RuntimeException(
                "Only verified vendors may receive purchase orders. Current status: " + status);
        }
    }
}
