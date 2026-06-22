package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.ChangeOrderStatus;
import com.procurement.procurementservice.domain.WorkflowEntityType;
import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseOrderChangeOrder;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.PurchaseOrderChangeOrderRepository;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import com.procurement.procurementservice.workflow.PurchaseOrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChangeOrderService {

    private final PurchaseOrderChangeOrderRepository changeOrderRepository;
    private final PurchaseOrderRepository poRepository;
    private final WorkflowEngineService workflowEngineService;
    private final BudgetService budgetService;
    private final OutboxService outboxService;

    private static final Set<String> AMENDABLE = Set.of(
        PurchaseOrderStatus.APPROVED,
        PurchaseOrderStatus.ACKNOWLEDGED,
        PurchaseOrderStatus.ISSUED
    );

    @Transactional(readOnly = true)
    public List<ChangeOrderResponse> listForPo(Long poId) {
        return changeOrderRepository.findByPurchaseOrderIdOrderByChangeNumberDesc(poId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ChangeOrderResponse> listPending() {
        Long tenantId = TenantContext.requireCurrentTenant();
        return changeOrderRepository
            .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, ChangeOrderStatus.PENDING_APPROVAL)
            .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ChangeOrderResponse get(Long id) {
        return toResponse(require(id));
    }

    @Transactional
    @DistributedLock(key = "'po:co:create:' + #poId", waitTime = 5, leaseTime = 30)
    public ChangeOrderResponse create(Long poId, ChangeOrderRequest request, Long userId) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));
        if (!AMENDABLE.contains(po.getStatus())) {
            throw new RuntimeException("Change orders only allowed for Approved / Acknowledged / Issued POs");
        }
        var open = changeOrderRepository.findFirstByPurchaseOrderIdAndStatusInOrderByChangeNumberDesc(
            poId, List.of(ChangeOrderStatus.DRAFT, ChangeOrderStatus.PENDING_APPROVAL));
        if (open.isPresent()) {
            throw new RuntimeException("PO already has an open change order (#" + open.get().getChangeNumber() + ")");
        }
        if (!hasAnyChange(request)) {
            throw new RuntimeException("Change order must propose at least one field change");
        }

        int next = changeOrderRepository.countByPurchaseOrderId(poId) + 1;
        PurchaseOrderChangeOrder co = new PurchaseOrderChangeOrder();
        co.setTenantId(po.getTenantId());
        co.setPurchaseOrderId(poId);
        co.setChangeNumber(next);
        co.setStatus(ChangeOrderStatus.DRAFT);
        co.setReason(request.getReason());
        co.setProposedVendorId(request.getProposedVendorId());
        co.setProposedTotalAmount(request.getProposedTotalAmount());
        co.setProposedExpectedDeliveryDate(request.getProposedExpectedDeliveryDate());
        co.setProposedCostCenter(request.getProposedCostCenter());
        co.setProposedGlAccount(request.getProposedGlAccount());
        co.setCreatedBy(userId);
        co.setCreatedAt(LocalDateTime.now());
        co.setCurrentApprovalLevel(1);
        return toResponse(changeOrderRepository.save(co));
    }

    @Transactional
    @DistributedLock(key = "'po:co:submit:' + #changeOrderId", waitTime = 5, leaseTime = 30)
    public ChangeOrderResponse submit(Long changeOrderId, Long userId) {
        PurchaseOrderChangeOrder co = require(changeOrderId);
        if (!ChangeOrderStatus.DRAFT.equals(co.getStatus())
                && !ChangeOrderStatus.REJECTED.equals(co.getStatus())) {
            throw new RuntimeException("Only DRAFT or REJECTED change orders can be submitted");
        }
        PurchaseOrder po = poRepository.findById(co.getPurchaseOrderId())
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        BigDecimal amount = co.getProposedTotalAmount() != null
            ? co.getProposedTotalAmount() : po.getTotalAmount();
        WorkflowMatchContext match = WorkflowMatchContext.of(
            null, null,
            co.getProposedCostCenter() != null ? co.getProposedCostCenter() : po.getCostCenter());

        if (workflowEngineService.isAutoApproved(po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER, amount)) {
            co.setStatus(ChangeOrderStatus.APPROVED);
            co.setApprovedBy(userId);
            co.setApprovedAt(LocalDateTime.now());
            changeOrderRepository.save(co);
            return applyInternal(co, po, userId);
        }

        co.setStatus(ChangeOrderStatus.PENDING_APPROVAL);
        co.setCurrentApprovalLevel(1);
        PurchaseOrderChangeOrder saved = changeOrderRepository.save(co);
        outboxService.enqueue("po.change_order.submitted", String.valueOf(saved.getId()),
            java.util.Map.of("changeOrderId", saved.getId(), "poId", po.getPoId(),
                "changeNumber", saved.getChangeNumber()));
        return toResponse(saved, po, match);
    }

    @Transactional
    @DistributedLock(key = "'po:co:approve:' + #changeOrderId", waitTime = 5, leaseTime = 30)
    public ChangeOrderResponse approve(Long changeOrderId, Long approverId, String approverRole) {
        PurchaseOrderChangeOrder co = require(changeOrderId);
        if (!ChangeOrderStatus.PENDING_APPROVAL.equals(co.getStatus())) {
            throw new RuntimeException("Change order is not pending approval");
        }
        PurchaseOrder po = poRepository.findById(co.getPurchaseOrderId())
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));

        BigDecimal amount = co.getProposedTotalAmount() != null
            ? co.getProposedTotalAmount() : po.getTotalAmount();
        WorkflowMatchContext match = WorkflowMatchContext.of(
            null, null,
            co.getProposedCostCenter() != null ? co.getProposedCostCenter() : po.getCostCenter());
        int level = co.getCurrentApprovalLevel() != null ? co.getCurrentApprovalLevel() : 1;

        if (!workflowEngineService.canApprove(po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER,
                amount, level, approverRole, approverId, null, match)) {
            throw new RuntimeException("Approver role '" + approverRole + "' cannot approve this change order");
        }

        if (workflowEngineService.isSequential(po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER)) {
            int required = workflowEngineService.requiredMaxLevel(
                po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER, amount, match);
            if (level >= required) {
                co.setStatus(ChangeOrderStatus.APPROVED);
                co.setApprovedBy(approverId);
                co.setApprovedAt(LocalDateTime.now());
            } else {
                co.setCurrentApprovalLevel(level + 1);
            }
        } else {
            co.setStatus(ChangeOrderStatus.APPROVED);
            co.setApprovedBy(approverId);
            co.setApprovedAt(LocalDateTime.now());
        }

        changeOrderRepository.save(co);
        if (ChangeOrderStatus.APPROVED.equals(co.getStatus())) {
            return applyInternal(co, po, approverId);
        }
        return toResponse(co, po, match);
    }

    @Transactional
    public ChangeOrderResponse reject(Long changeOrderId, Long rejectorId, String comments) {
        PurchaseOrderChangeOrder co = require(changeOrderId);
        if (!ChangeOrderStatus.PENDING_APPROVAL.equals(co.getStatus())
                && !ChangeOrderStatus.DRAFT.equals(co.getStatus())) {
            throw new RuntimeException("Cannot reject change order in status " + co.getStatus());
        }
        co.setStatus(ChangeOrderStatus.REJECTED);
        changeOrderRepository.save(co);
        outboxService.enqueue("po.change_order.rejected", String.valueOf(co.getId()),
            java.util.Map.of("changeOrderId", co.getId(), "rejectedBy", rejectorId,
                "comments", comments != null ? comments : ""));
        return toResponse(co);
    }

    private ChangeOrderResponse applyInternal(PurchaseOrderChangeOrder co, PurchaseOrder po, Long actorId) {
        BigDecimal oldAmount = po.getTotalAmount() != null ? po.getTotalAmount() : BigDecimal.ZERO;
        if (co.getProposedVendorId() != null) po.setVendorId(co.getProposedVendorId());
        if (co.getProposedTotalAmount() != null) po.setTotalAmount(co.getProposedTotalAmount());
        if (co.getProposedExpectedDeliveryDate() != null) {
            po.setExpectedDeliveryDate(co.getProposedExpectedDeliveryDate());
        }
        if (co.getProposedCostCenter() != null) po.setCostCenter(co.getProposedCostCenter());
        if (co.getProposedGlAccount() != null) po.setGlAccount(co.getProposedGlAccount());
        poRepository.save(po);

        BigDecimal newAmount = po.getTotalAmount() != null ? po.getTotalAmount() : BigDecimal.ZERO;
        BigDecimal delta = newAmount.subtract(oldAmount);
        if (delta.compareTo(BigDecimal.ZERO) != 0) {
            budgetService.adjustCommitted(po.getTenantId(), null, po.getCostCenter(),
                delta, po.getCurrency());
        }

        co.setStatus(ChangeOrderStatus.APPLIED);
        co.setAppliedAt(LocalDateTime.now());
        changeOrderRepository.save(co);

        outboxService.enqueue("po.change_order.applied", String.valueOf(co.getId()),
            java.util.Map.of(
                "changeOrderId", co.getId(),
                "poId", po.getPoId(),
                "changeNumber", co.getChangeNumber(),
                "appliedBy", actorId,
                "amountDelta", delta
            ));
        log.info("Applied change order #{} to PO {}", co.getChangeNumber(), po.getPoId());
        return toResponse(co, po, null);
    }

    private boolean hasAnyChange(ChangeOrderRequest request) {
        return request.getProposedVendorId() != null
            || request.getProposedTotalAmount() != null
            || request.getProposedExpectedDeliveryDate() != null
            || (request.getProposedCostCenter() != null && !request.getProposedCostCenter().isBlank())
            || (request.getProposedGlAccount() != null && !request.getProposedGlAccount().isBlank());
    }

    private PurchaseOrderChangeOrder require(Long id) {
        return changeOrderRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Change order not found"));
    }

    private ChangeOrderResponse toResponse(PurchaseOrderChangeOrder co) {
        PurchaseOrder po = poRepository.findById(co.getPurchaseOrderId()).orElse(null);
        return toResponse(co, po, null);
    }

    private ChangeOrderResponse toResponse(PurchaseOrderChangeOrder co, PurchaseOrder po,
                                           WorkflowMatchContext match) {
        WorkflowContextDto ctx = null;
        String requiredRole = null;
        if (ChangeOrderStatus.PENDING_APPROVAL.equals(co.getStatus()) && po != null) {
            BigDecimal amount = co.getProposedTotalAmount() != null
                ? co.getProposedTotalAmount() : po.getTotalAmount();
            WorkflowMatchContext m = match != null ? match
                : WorkflowMatchContext.of(null, null,
                    co.getProposedCostCenter() != null ? co.getProposedCostCenter() : po.getCostCenter());
            int level = co.getCurrentApprovalLevel() != null ? co.getCurrentApprovalLevel() : 1;
            ctx = workflowEngineService.buildContext(
                po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER, amount, level, null, m);
            requiredRole = ctx.getRequiredApproverRole();
        }
        return ChangeOrderResponse.builder()
            .id(co.getId())
            .purchaseOrderId(co.getPurchaseOrderId())
            .poNumber(po != null ? "PO-" + String.format("%06d", po.getPoId()) : null)
            .changeNumber(co.getChangeNumber())
            .status(co.getStatus())
            .reason(co.getReason())
            .proposedVendorId(co.getProposedVendorId())
            .proposedTotalAmount(co.getProposedTotalAmount())
            .proposedExpectedDeliveryDate(co.getProposedExpectedDeliveryDate())
            .proposedCostCenter(co.getProposedCostCenter())
            .proposedGlAccount(co.getProposedGlAccount())
            .createdBy(co.getCreatedBy())
            .createdAt(co.getCreatedAt())
            .approvedBy(co.getApprovedBy())
            .approvedAt(co.getApprovedAt())
            .appliedAt(co.getAppliedAt())
            .currentApprovalLevel(co.getCurrentApprovalLevel())
            .requiredApproverRole(requiredRole)
            .workflowContext(ctx)
            .build();
    }
}
