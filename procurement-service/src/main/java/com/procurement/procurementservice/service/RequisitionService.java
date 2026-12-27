package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.WorkflowEntityType;
import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.entity.ApprovalHistory;
import com.procurement.procurementservice.entity.PurchaseRequisition;
import com.procurement.procurementservice.entity.RequisitionItem;
import com.procurement.procurementservice.entity.RequisitionItemAllocation;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.ApprovalHistoryRepository;
import com.procurement.procurementservice.repository.PurchaseRequisitionRepository;
import com.procurement.procurementservice.repository.RequisitionItemAllocationRepository;
import com.procurement.procurementservice.repository.RequisitionSpecifications;
import com.procurement.procurementservice.tenant.TenantContext;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RequisitionService {

    private final PurchaseRequisitionRepository requisitionRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final RequisitionItemAllocationRepository allocationRepository;
    private final WorkflowEngineService workflowEngineService;
    private final DelegationService delegationService;
    private final OutboxService outboxService;
    private final BudgetService budgetService;
    private final PolicyService policyService;

    @Transactional
    public RequisitionResponse createRequisition(RequisitionRequest request, Long requesterId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        PurchaseRequisition requisition = new PurchaseRequisition();
        requisition.setTenantId(tenantId);
        requisition.setRequisitionNumber("REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        requisition.setRequesterId(requesterId);
        requisition.setDepartment(request.getDepartment());
        requisition.setJustification(request.getJustification());
        requisition.setEstimatedBudget(request.getEstimatedBudget());
        requisition.setStatus(RequisitionStatus.DRAFT);
        requisition.setCurrentApprovalLevel(0);
        requisition.setCostCenter(request.getCostCenter());
        requisition.setGlAccount(request.getGlAccount());
        requisition.setCurrency(request.getCurrency() != null && !request.getCurrency().isBlank()
            ? request.getCurrency().trim().toUpperCase() : "USD");
        requisition.setCreatedAt(LocalDateTime.now());
        requisition.setUpdatedAt(LocalDateTime.now());

        PurchaseRequisition savedRequisition = requisitionRepository.save(requisition);

        List<RequisitionItem> items = request.getItems().stream()
            .map(itemReq -> {
                RequisitionItem item = new RequisitionItem();
                item.setTenantId(tenantId);
                item.setRequisition(savedRequisition);
                item.setItemCode(itemReq.getItemCode());
                item.setItemName(itemReq.getItemName());
                item.setDescription(itemReq.getDescription());
                item.setQuantity(itemReq.getQuantity());
                item.setAllocatedQuantity(0);
                item.setUnit(itemReq.getUnit());
                item.setEstimatedUnitPrice(itemReq.getEstimatedUnitPrice());
                item.setCategory(itemReq.getCategory());
                item.setInventoryItemId(itemReq.getInventoryItemId());
                return item;
            })
            .collect(Collectors.toList());

        savedRequisition.setItems(items);
        requisitionRepository.save(savedRequisition);

        log.info("Requisition created: {}", savedRequisition.getRequisitionNumber());
        return mapToRequisitionResponse(savedRequisition);
    }

    @Transactional(readOnly = true)
    public PagedResponse<RequisitionResponse> getAllRequisitions(
            int page,
            int size,
            String search,
            String status,
            String statuses,
            String sort) {
        Specification<PurchaseRequisition> spec = RequisitionSpecifications.combine(search, status, statuses);
        Page<PurchaseRequisition> p = requisitionRepository.findAll(
            spec, PageRequest.of(page, size, resolveRequisitionSort(sort)));
        return PagedResponse.<RequisitionResponse>builder()
            .content(p.getContent().stream().map(this::mapToRequisitionResponse).collect(Collectors.toList()))
            .page(p.getNumber()).size(p.getSize())
            .totalElements(p.getTotalElements()).totalPages(p.getTotalPages()).last(p.isLast()).build();
    }

    private Sort resolveRequisitionSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return switch (sort) {
            case "date-asc" -> Sort.by(Sort.Direction.ASC, "createdAt");
            case "budget-asc" -> Sort.by(Sort.Direction.ASC, "estimatedBudget");
            case "budget-desc" -> Sort.by(Sort.Direction.DESC, "estimatedBudget");
            case "number-asc" -> Sort.by(Sort.Direction.ASC, "requisitionNumber");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }

    @Transactional(readOnly = true)
    public RequisitionResponse getRequisition(Long requisitionId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found"));
        return mapToRequisitionResponse(requisition);
    }

    @Transactional(readOnly = true)
    public List<RequisitionResponse> getRequisitionsByStatus(String status) {
        return requisitionRepository.findByStatus(status).stream()
            .map(this::mapToRequisitionResponse)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<RequisitionResponse> getMyRequisitions(Long requesterId) {
        return requisitionRepository.findByRequesterId(requesterId).stream()
            .map(this::mapToRequisitionResponse)
            .collect(Collectors.toList());
    }

    @Transactional
    @DistributedLock(key = "'pr:update:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public RequisitionResponse updateRequisition(Long requisitionId, RequisitionRequest request, Long requesterId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found"));

        if (!requisition.getRequesterId().equals(requesterId)) {
            throw new RuntimeException("Only the requester can update this requisition");
        }
        if (!RequisitionStatus.DRAFT.equals(requisition.getStatus())
                && !RequisitionStatus.REJECTED.equals(requisition.getStatus())) {
            throw new RuntimeException("Only DRAFT or REJECTED requisitions can be updated");
        }

        Long tenantId = requisition.getTenantId();
        requisition.setDepartment(request.getDepartment());
        requisition.setJustification(request.getJustification());
        requisition.setEstimatedBudget(request.getEstimatedBudget());
        requisition.setCostCenter(request.getCostCenter());
        requisition.setGlAccount(request.getGlAccount());
        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            requisition.setCurrency(request.getCurrency().trim().toUpperCase());
        }
        if (RequisitionStatus.REJECTED.equals(requisition.getStatus())) {
            RequisitionStatus.validateTransition(requisition.getStatus(), RequisitionStatus.DRAFT);
            requisition.setStatus(RequisitionStatus.DRAFT);
            requisition.setCurrentApprovalLevel(0);
        }
        requisition.setUpdatedAt(LocalDateTime.now());

        if (requisition.getItems() != null) {
            requisition.getItems().clear();
        }
        List<RequisitionItem> items = request.getItems().stream()
            .map(itemReq -> {
                RequisitionItem item = new RequisitionItem();
                item.setTenantId(tenantId);
                item.setRequisition(requisition);
                item.setItemCode(itemReq.getItemCode());
                item.setItemName(itemReq.getItemName());
                item.setDescription(itemReq.getDescription());
                item.setQuantity(itemReq.getQuantity());
                item.setAllocatedQuantity(0);
                item.setUnit(itemReq.getUnit());
                item.setEstimatedUnitPrice(itemReq.getEstimatedUnitPrice());
                item.setCategory(itemReq.getCategory());
                item.setInventoryItemId(itemReq.getInventoryItemId());
                return item;
            })
            .collect(Collectors.toList());
        if (requisition.getItems() == null) {
            requisition.setItems(items);
        } else {
            requisition.getItems().addAll(items);
        }

        PurchaseRequisition saved = requisitionRepository.save(requisition);
        publishRequisitionEvent("pr.amended", saved, Map.of("amendedBy", requesterId));
        log.info("Requisition updated: {}", saved.getRequisitionNumber());
        return mapToRequisitionResponse(saved);
    }

    @Transactional
    @DistributedLock(key = "'pr:cancel:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public RequisitionResponse cancelRequisition(Long requisitionId, Long requesterId, String comments) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found"));

        if (!requisition.getRequesterId().equals(requesterId)) {
            throw new RuntimeException("Only the requester can cancel this requisition");
        }
        RequisitionStatus.validateTransition(requisition.getStatus(), RequisitionStatus.CANCELLED);
        if (RequisitionStatus.PENDING_APPROVAL.equals(requisition.getStatus())) {
            budgetService.releaseReserved(requisition.getTenantId(), requisition.getDepartment(),
                requisition.getCostCenter(), requisition.getEstimatedBudget(), requisition.getCurrency());
        }
        requisition.setStatus(RequisitionStatus.CANCELLED);
        requisition.setUpdatedAt(LocalDateTime.now());
        PurchaseRequisition saved = requisitionRepository.save(requisition);
        publishRequisitionEvent("pr.cancelled", saved, Map.of(
            "cancelledBy", requesterId,
            "comments", comments != null ? comments : ""
        ));
        log.info("Requisition cancelled: {}", saved.getRequisitionNumber());
        return mapToRequisitionResponse(saved);
    }

    @Transactional
    @DistributedLock(key = "'pr:submit:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public RequisitionResponse submitRequisition(Long requisitionId, Long requesterId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found"));

        if (!requisition.getRequesterId().equals(requesterId)) {
            throw new RuntimeException("Only the requester can submit this requisition");
        }
        RequisitionStatus.validateTransition(requisition.getStatus(), RequisitionStatus.PENDING_APPROVAL);

        Long tenantId = requisition.getTenantId();
        BigDecimal budget = requisition.getEstimatedBudget() != null
            ? requisition.getEstimatedBudget() : BigDecimal.ZERO;

        // Soft-reserve against tenant budget (no-op if no budgets configured)
        budgetService.reserve(tenantId, requisition.getDepartment(), requisition.getCostCenter(),
            budget, requisition.getCurrency());

        String primaryCategory = requisition.getItems() != null && !requisition.getItems().isEmpty()
            ? requisition.getItems().get(0).getCategory() : null;
        policyService.evaluate(tenantId, budget, requisition.getDepartment(), primaryCategory,
            requisition.getCostCenter(), null, false);

        if (workflowEngineService.isAutoApproved(tenantId, WorkflowEntityType.REQUISITION, budget)) {
            requisition.setStatus(RequisitionStatus.APPROVED);
            requisition.setCurrentApprovalLevel(1);
            requisition.setUpdatedAt(LocalDateTime.now());
            PurchaseRequisition updated = requisitionRepository.save(requisition);

            ApprovalHistory history = new ApprovalHistory();
            history.setTenantId(tenantId);
            history.setRequisition(updated);
            history.setApproverId(requesterId);
            history.setApproverRole("SYSTEM");
            history.setApprovalLevel(1);
            history.setDecision("APPROVED");
            history.setComments("Auto-approved per tenant workflow configuration");
            history.setApprovedAt(LocalDateTime.now());
            approvalHistoryRepository.save(history);

            budgetService.commit(tenantId, updated.getDepartment(), updated.getCostCenter(),
                budget, updated.getCurrency(), true);

            publishRequisitionEvent("pr.submitted", updated, Map.of("autoApproved", true));
            publishRequisitionEvent("pr.approved", updated, Map.of("autoApproved", true));
            log.info("Requisition auto-approved on submit: {}", updated.getRequisitionNumber());
            return mapToRequisitionResponse(updated);
        }

        requisition.setStatus(RequisitionStatus.PENDING_APPROVAL);
        requisition.setCurrentApprovalLevel(1);
        requisition.setUpdatedAt(LocalDateTime.now());
        PurchaseRequisition updated = requisitionRepository.save(requisition);
        publishRequisitionEvent("pr.submitted", updated, Map.of("autoApproved", false));
        log.info("Requisition submitted for approval: {}", requisition.getRequisitionNumber());
        return mapToRequisitionResponse(updated);
    }

    @Transactional
    @DistributedLock(key = "'pr:approve:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public RequisitionResponse approveRequisition(Long requisitionId, ApprovalRequest request, Long approverId, String approverRole) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found"));

        if (!RequisitionStatus.PENDING_APPROVAL.equals(requisition.getStatus())) {
            throw new RuntimeException("Requisition is not pending approval");
        }

        int currentLevel = requisition.getCurrentApprovalLevel();
        Long tenantId = TenantContext.requireCurrentTenant();
        BigDecimal budget = requisition.getEstimatedBudget() != null
            ? requisition.getEstimatedBudget() : BigDecimal.ZERO;
        String primaryCategory = requisition.getItems() != null && !requisition.getItems().isEmpty()
            ? requisition.getItems().get(0).getCategory() : null;
        WorkflowMatchContext match = WorkflowMatchContext.of(
            requisition.getDepartment(), primaryCategory, requisition.getCostCenter());

        Set<String> approvedRoles = approvalHistoryRepository
            .findByRequisitionRequisitionIdOrderByApprovedAtAsc(requisitionId).stream()
            .filter(h -> "APPROVED".equalsIgnoreCase(h.getDecision()))
            .map(h -> h.getApproverRole() != null ? h.getApproverRole().toUpperCase() : "")
            .filter(r -> !r.isBlank())
            .collect(Collectors.toCollection(HashSet::new));
        Set<String> pendingParallel = workflowEngineService.isParallel(tenantId, WorkflowEntityType.REQUISITION)
            ? workflowEngineService.pendingParallelRoles(
                tenantId, WorkflowEntityType.REQUISITION, budget, approvedRoles, match)
            : null;

        if (!workflowEngineService.canApprove(tenantId, WorkflowEntityType.REQUISITION,
                budget, currentLevel, approverRole, approverId, pendingParallel, match)) {
            String requiredRole = workflowEngineService.buildContext(
                tenantId, WorkflowEntityType.REQUISITION, budget, currentLevel, pendingParallel, match)
                .getRequiredApproverRole();
            throw new RuntimeException(
                "Approval requires role " + requiredRole
                    + " — your role is " + approverRole);
        }

        if (approvalHistoryRepository.existsByRequisitionRequisitionIdAndApproverIdAndApprovalLevel(
                requisitionId, approverId, currentLevel)) {
            throw new RuntimeException("You have already submitted a decision for this approval level");
        }

        String historyRole = "REJECTED".equals(request.getDecision())
            ? (approverRole != null ? approverRole.toUpperCase() : "UNKNOWN")
            : resolveActingRole(tenantId, approverId, approverRole,
                WorkflowEntityType.REQUISITION, pendingParallel, currentLevel, budget);

        ApprovalHistory history = new ApprovalHistory();
        history.setTenantId(tenantId);
        history.setRequisition(requisition);
        history.setApproverId(approverId);
        history.setApproverRole(historyRole);
        history.setApprovalLevel(currentLevel);
        history.setDecision(request.getDecision());
        history.setComments(request.getComments());
        history.setApprovedAt(LocalDateTime.now());
        approvalHistoryRepository.save(history);

        if ("REJECTED".equals(request.getDecision())) {
            requisition.setStatus(RequisitionStatus.REJECTED);
        } else if (workflowEngineService.isParallel(tenantId, WorkflowEntityType.REQUISITION)) {
            approvedRoles.add(historyRole.toUpperCase());
            Set<String> stillPending = workflowEngineService.pendingParallelRoles(
                tenantId, WorkflowEntityType.REQUISITION, budget, approvedRoles, match);
            if (stillPending.isEmpty()) {
                requisition.setStatus(RequisitionStatus.APPROVED);
            }
        } else if (workflowEngineService.isSequential(tenantId, WorkflowEntityType.REQUISITION)) {
            int requiredLevel = workflowEngineService.requiredMaxLevel(
                tenantId, WorkflowEntityType.REQUISITION, budget, match);
            if (currentLevel >= requiredLevel) {
                requisition.setStatus(RequisitionStatus.APPROVED);
            } else {
                requisition.setCurrentApprovalLevel(currentLevel + 1);
            }
        } else {
            requisition.setStatus(RequisitionStatus.APPROVED);
        }

        requisition.setUpdatedAt(LocalDateTime.now());
        PurchaseRequisition updatedRequisition = requisitionRepository.save(requisition);

        if (RequisitionStatus.REJECTED.equals(updatedRequisition.getStatus())) {
            budgetService.releaseReserved(tenantId, updatedRequisition.getDepartment(),
                updatedRequisition.getCostCenter(), budget, updatedRequisition.getCurrency());
            publishRequisitionEvent("pr.rejected", updatedRequisition, Map.of(
                "rejectedBy", approverId,
                "comments", request.getComments() != null ? request.getComments() : "",
                "approvalLevel", currentLevel
            ));
        } else if (RequisitionStatus.APPROVED.equals(updatedRequisition.getStatus())) {
            budgetService.commit(tenantId, updatedRequisition.getDepartment(),
                updatedRequisition.getCostCenter(), budget, updatedRequisition.getCurrency(), true);
            publishRequisitionEvent("pr.approved", updatedRequisition, Map.of(
                "approvedBy", approverId,
                "approvalLevel", currentLevel
            ));
        }

        log.info("Requisition {} {} at level {} by {} ({})", requisitionId, request.getDecision(), currentLevel, approverId, approverRole);
        return mapToRequisitionResponse(updatedRequisition);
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

    /**
     * Allocate a subset of approved requisition lines for sourcing (RFQ/RFI).
     * Remaining quantity stays open for subsequent splits.
     */
    @Transactional
    @DistributedLock(key = "'pr:split:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public RequisitionSplitResponse splitRequisition(Long requisitionId, RequisitionSplitRequest request, Long userId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found: " + requisitionId));
        if (!RequisitionStatus.APPROVED.equals(requisition.getStatus())) {
            throw new RuntimeException("Only approved requisitions can be split for sourcing (status="
                + requisition.getStatus() + ")");
        }
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new RuntimeException("Select at least one line to split");
        }

        Map<Long, RequisitionItem> byId = requisition.getItems() != null
            ? requisition.getItems().stream().collect(Collectors.toMap(RequisitionItem::getItemId, i -> i))
            : Map.of();

        List<RequisitionSplitResponse.SplitLineResult> results = new ArrayList<>();
        List<Long> allocationIds = new ArrayList<>();
        int totalQty = 0;
        BigDecimal estimated = BigDecimal.ZERO;
        Long tenantId = TenantContext.requireCurrentTenant();

        for (RequisitionSplitRequest.SplitLine line : request.getItems()) {
            RequisitionItem item = byId.get(line.getItemId());
            if (item == null) {
                throw new RuntimeException("Item " + line.getItemId() + " not on this requisition");
            }
            int ordered = item.getQuantity() != null ? item.getQuantity() : 0;
            int allocated = item.getAllocatedQuantity() != null ? item.getAllocatedQuantity() : 0;
            int remaining = ordered - allocated;
            if (line.getQuantity() > remaining) {
                throw new RuntimeException("Item " + item.getItemCode() + ": requested "
                    + line.getQuantity() + " exceeds remaining " + remaining);
            }
            item.setAllocatedQuantity(allocated + line.getQuantity());

            RequisitionItemAllocation alloc = new RequisitionItemAllocation();
            alloc.setTenantId(tenantId);
            alloc.setRequisitionId(requisitionId);
            alloc.setRequisitionItemId(item.getItemId());
            alloc.setRfqId(request.getRfqId());
            alloc.setQuantityAllocated(line.getQuantity());
            alloc.setAllocatedBy(userId);
            alloc.setAllocatedAt(LocalDateTime.now());
            alloc = allocationRepository.save(alloc);
            allocationIds.add(alloc.getId());

            totalQty += line.getQuantity();
            if (item.getEstimatedUnitPrice() != null) {
                estimated = estimated.add(item.getEstimatedUnitPrice()
                    .multiply(BigDecimal.valueOf(line.getQuantity())));
            }
            results.add(RequisitionSplitResponse.SplitLineResult.builder()
                .allocationId(alloc.getId())
                .itemId(item.getItemId())
                .itemCode(item.getItemCode())
                .itemName(item.getItemName())
                .category(item.getCategory())
                .quantity(line.getQuantity())
                .remainingQuantity(ordered - item.getAllocatedQuantity())
                .estimatedUnitPrice(item.getEstimatedUnitPrice())
                .unit(item.getUnit())
                .inventoryItemId(item.getInventoryItemId())
                .build());
        }

        requisitionRepository.save(requisition);
        publishRequisitionEvent("pr.split", requisition, Map.of(
            "allocatedBy", userId,
            "rfqId", request.getRfqId() != null ? request.getRfqId() : 0L,
            "totalQuantity", totalQty,
            "lineCount", results.size(),
            "allocationIds", allocationIds
        ));

        return RequisitionSplitResponse.builder()
            .requisitionId(requisitionId)
            .requisitionNumber(requisition.getRequisitionNumber())
            .rfqId(request.getRfqId())
            .allocationIds(allocationIds)
            .items(results)
            .totalQuantityAllocated(totalQty)
            .estimatedValue(estimated)
            .build();
    }

    /**
     * Link split allocations to an RFQ/RFI created after allocate-then-create.
     */
    @Transactional
    @DistributedLock(key = "'pr:split:' + #requisitionId", waitTime = 5, leaseTime = 30)
    public List<RequisitionAllocationResponse> linkAllocationsToRfq(
            Long requisitionId, LinkRfqAllocationsRequest request, Long userId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found: " + requisitionId));
        if (!RequisitionStatus.APPROVED.equals(requisition.getStatus())
            && !RequisitionStatus.CONVERTED_TO_PO.equals(requisition.getStatus())) {
            throw new RuntimeException("Requisition must be APPROVED to link sourcing events (status="
                + requisition.getStatus() + ")");
        }
        if (request.getRfqId() == null) {
            throw new RuntimeException("rfqId is required");
        }

        List<RequisitionItemAllocation> targets;
        if (request.getAllocationIds() != null && !request.getAllocationIds().isEmpty()) {
            targets = allocationRepository.findByIdInAndRequisitionId(request.getAllocationIds(), requisitionId);
            if (targets.size() != request.getAllocationIds().size()) {
                throw new RuntimeException("One or more allocation ids do not belong to this requisition");
            }
        } else {
            targets = allocationRepository.findByRequisitionIdOrderByAllocatedAtDesc(requisitionId).stream()
                .filter(a -> a.getRfqId() == null)
                .collect(Collectors.toList());
        }
        if (targets.isEmpty()) {
            throw new RuntimeException("No allocations to link for requisition " + requisitionId);
        }

        for (RequisitionItemAllocation alloc : targets) {
            if (alloc.getRfqId() != null && !alloc.getRfqId().equals(request.getRfqId())) {
                throw new RuntimeException("Allocation " + alloc.getId()
                    + " is already linked to RFQ " + alloc.getRfqId());
            }
            alloc.setRfqId(request.getRfqId());
        }
        allocationRepository.saveAll(targets);

        publishRequisitionEvent("pr.split.linked", requisition, Map.of(
            "linkedBy", userId,
            "rfqId", request.getRfqId(),
            "allocationIds", targets.stream().map(RequisitionItemAllocation::getId).collect(Collectors.toList()),
            "lineCount", targets.size()
        ));

        Map<Long, RequisitionItem> itemsById = requisition.getItems() != null
            ? requisition.getItems().stream().collect(Collectors.toMap(RequisitionItem::getItemId, i -> i))
            : Map.of();
        return targets.stream().map(a -> toAllocationResponse(a, itemsById.get(a.getRequisitionItemId())))
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<RequisitionAllocationResponse> listAllocations(Long requisitionId) {
        PurchaseRequisition requisition = requisitionRepository.findById(requisitionId)
            .orElseThrow(() -> new RuntimeException("Requisition not found: " + requisitionId));
        Map<Long, RequisitionItem> itemsById = requisition.getItems() != null
            ? requisition.getItems().stream().collect(Collectors.toMap(RequisitionItem::getItemId, i -> i))
            : Map.of();
        return allocationRepository.findByRequisitionIdOrderByAllocatedAtDesc(requisitionId).stream()
            .map(a -> toAllocationResponse(a, itemsById.get(a.getRequisitionItemId())))
            .collect(Collectors.toList());
    }

    private RequisitionAllocationResponse toAllocationResponse(RequisitionItemAllocation alloc, RequisitionItem item) {
        return RequisitionAllocationResponse.builder()
            .allocationId(alloc.getId())
            .requisitionId(alloc.getRequisitionId())
            .requisitionItemId(alloc.getRequisitionItemId())
            .rfqId(alloc.getRfqId())
            .quantityAllocated(alloc.getQuantityAllocated())
            .allocatedBy(alloc.getAllocatedBy())
            .allocatedAt(alloc.getAllocatedAt())
            .itemCode(item != null ? item.getItemCode() : null)
            .itemName(item != null ? item.getItemName() : null)
            .build();
    }

    private void publishRequisitionEvent(String topic, PurchaseRequisition requisition, Map<String, Object> extra) {
        Map<String, Object> event = new HashMap<>();
        event.put("tenantId", requisition.getTenantId());
        event.put("requisitionId", requisition.getRequisitionId());
        event.put("requisitionNumber", requisition.getRequisitionNumber());
        event.put("requesterId", requisition.getRequesterId());
        event.put("department", requisition.getDepartment());
        event.put("estimatedBudget", requisition.getEstimatedBudget());
        event.put("status", requisition.getStatus());
        event.put("occurredAt", LocalDateTime.now().toString());
        if (extra != null) event.putAll(extra);
        outboxService.enqueue(topic, String.valueOf(requisition.getRequisitionId()), event);
    }

    private RequisitionResponse mapToRequisitionResponse(PurchaseRequisition requisition) {
        Long tenantId = requisition.getTenantId();
        BigDecimal budget = requisition.getEstimatedBudget() != null
            ? requisition.getEstimatedBudget() : BigDecimal.ZERO;
        WorkflowContextDto workflowContext = null;
        String requiredApproverRole = null;
        if (RequisitionStatus.PENDING_APPROVAL.equals(requisition.getStatus())) {
            int level = requisition.getCurrentApprovalLevel() != null && requisition.getCurrentApprovalLevel() > 0
                ? requisition.getCurrentApprovalLevel() : 1;
            Set<String> approvedRoles = approvalHistoryRepository
                .findByRequisitionRequisitionIdOrderByApprovedAtAsc(requisition.getRequisitionId()).stream()
                .filter(h -> "APPROVED".equalsIgnoreCase(h.getDecision()))
                .map(h -> h.getApproverRole() != null ? h.getApproverRole().toUpperCase() : "")
                .filter(r -> !r.isBlank())
                .collect(Collectors.toCollection(HashSet::new));
            Set<String> pending = workflowEngineService.isParallel(tenantId, WorkflowEntityType.REQUISITION)
                ? workflowEngineService.pendingParallelRoles(
                    tenantId, WorkflowEntityType.REQUISITION, budget, approvedRoles)
                : null;
            workflowContext = workflowEngineService.buildContext(
                tenantId, WorkflowEntityType.REQUISITION, budget, level, pending);
            requiredApproverRole = workflowContext.getRequiredApproverRole();
        }
        return RequisitionResponse.builder()
            .requisitionId(requisition.getRequisitionId())
            .requisitionNumber(requisition.getRequisitionNumber())
            .requesterId(requisition.getRequesterId())
            .department(requisition.getDepartment())
            .justification(requisition.getJustification())
            .estimatedBudget(requisition.getEstimatedBudget())
            .status(requisition.getStatus())
            .currentApprovalLevel(requisition.getCurrentApprovalLevel())
            .costCenter(requisition.getCostCenter())
            .glAccount(requisition.getGlAccount())
            .currency(requisition.getCurrency())
            .requiredApproverRole(requiredApproverRole)
            .requiredMaxApprovalLevel(workflowContext != null
                ? workflowContext.getRequiredMaxLevel() : null)
            .workflowContext(workflowContext)
            .createdAt(requisition.getCreatedAt())
            .updatedAt(requisition.getUpdatedAt())
            .items(requisition.getItems() != null ? requisition.getItems().stream()
                .map(item -> {
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    int alloc = item.getAllocatedQuantity() != null ? item.getAllocatedQuantity() : 0;
                    return RequisitionItemResponse.builder()
                        .itemId(item.getItemId())
                        .itemCode(item.getItemCode())
                        .itemName(item.getItemName())
                        .description(item.getDescription())
                        .quantity(qty)
                        .allocatedQuantity(alloc)
                        .remainingQuantity(Math.max(0, qty - alloc))
                        .unit(item.getUnit())
                        .estimatedUnitPrice(item.getEstimatedUnitPrice())
                        .category(item.getCategory())
                        .inventoryItemId(item.getInventoryItemId())
                        .build();
                })
                .collect(Collectors.toList()) : null)
            .approvalHistory(requisition.getApprovalHistory() != null ? requisition.getApprovalHistory().stream()
                .map(hist -> ApprovalHistoryResponse.builder()
                    .approvalId(hist.getApprovalId())
                    .approverId(hist.getApproverId())
                    .approverRole(hist.getApproverRole())
                    .approvalLevel(hist.getApprovalLevel())
                    .decision(hist.getDecision())
                    .comments(hist.getComments())
                    .approvedAt(hist.getApprovedAt())
                    .build())
                .collect(Collectors.toList()) : null)
            .build();
    }
}
