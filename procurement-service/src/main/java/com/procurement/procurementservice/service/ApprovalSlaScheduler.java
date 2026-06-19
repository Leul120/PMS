package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.WorkflowEntityType;
import com.procurement.procurementservice.entity.ApprovalWorkflowDefinition;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseRequisition;
import com.procurement.procurementservice.repository.OutboxEventRepository;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import com.procurement.procurementservice.repository.PurchaseRequisitionRepository;
import com.procurement.procurementservice.workflow.PurchaseOrderStatus;
import com.procurement.procurementservice.workflow.RequisitionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Emits approval.reminder / approval.escalated outbox events for overdue pending docs.
 * Each SLA signal is emitted at most once per document (deduped via outbox message key).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ApprovalSlaScheduler {

    private final PurchaseOrderRepository poRepository;
    private final PurchaseRequisitionRepository requisitionRepository;
    private final WorkflowEngineService workflowEngineService;
    private final OutboxService outboxService;
    private final OutboxEventRepository outboxEventRepository;

    @Scheduled(fixedDelayString = "${procurement.sla.poll-ms:300000}")
    @Transactional
    public void checkPendingApprovals() {
        List<PurchaseOrder> pendingPos = poRepository.findAll().stream()
            .filter(po -> PurchaseOrderStatus.PENDING_APPROVAL.equals(po.getStatus()))
            .toList();
        for (PurchaseOrder po : pendingPos) {
            checkPo(po);
        }
        List<PurchaseRequisition> pendingPrs = requisitionRepository.findByStatus(RequisitionStatus.PENDING_APPROVAL);
        for (PurchaseRequisition pr : pendingPrs) {
            checkPr(pr);
        }
    }

    private void checkPo(PurchaseOrder po) {
        ApprovalWorkflowDefinition def = workflowEngineService.getActiveDefinition(
            po.getTenantId(), WorkflowEntityType.PURCHASE_ORDER);
        LocalDateTime since = po.getPendingSince() != null ? po.getPendingSince()
            : (po.getIssueDate() != null ? po.getIssueDate().atStartOfDay() : null);
        if (since == null) return;
        emitIfDue(def, since, "PO", po.getPoId(), po.getTenantId(),
            po.getTotalAmount(), po.getCurrentApprovalLevel(), po.getCreatedBy());
    }

    private void checkPr(PurchaseRequisition pr) {
        ApprovalWorkflowDefinition def = workflowEngineService.getActiveDefinition(
            pr.getTenantId(), WorkflowEntityType.REQUISITION);
        LocalDateTime since = pr.getUpdatedAt() != null ? pr.getUpdatedAt() : pr.getCreatedAt();
        if (since == null) return;
        emitIfDue(def, since, "PR", pr.getRequisitionId(), pr.getTenantId(),
            pr.getEstimatedBudget(), pr.getCurrentApprovalLevel(), pr.getRequesterId());
    }

    private void emitIfDue(ApprovalWorkflowDefinition def, LocalDateTime since,
                           String docType, Long docId, Long tenantId,
                           Object amount, Integer level, Long requestedBy) {
        long hours = java.time.Duration.between(since, LocalDateTime.now()).toHours();
        Integer remind = def.getRemindAfterHours();
        Integer escalate = def.getEscalateAfterHours();

        if (remind != null && remind > 0 && hours >= remind
                && (escalate == null || hours < escalate)) {
            String key = docType + "-" + docId + "-reminder";
            if (!outboxEventRepository.existsByTopicAndMessageKey("approval.reminder", key)) {
                Map<String, Object> event = baseEvent(tenantId, docType, docId, amount, level, requestedBy, hours);
                event.put("slaType", "REMINDER");
                outboxService.enqueue("approval.reminder", key, event);
                log.info("SLA reminder enqueued for {} {}", docType, docId);
            }
        }
        if (escalate != null && escalate > 0 && hours >= escalate) {
            String key = docType + "-" + docId + "-escalation";
            if (!outboxEventRepository.existsByTopicAndMessageKey("approval.escalated", key)) {
                Map<String, Object> event = baseEvent(tenantId, docType, docId, amount, level, requestedBy, hours);
                event.put("slaType", "ESCALATION");
                event.put("escalateToRole", def.getEscalateToRole());
                outboxService.enqueue("approval.escalated", key, event);
                log.info("SLA escalation enqueued for {} {}", docType, docId);
            }
        }
    }

    private Map<String, Object> baseEvent(Long tenantId, String docType, Long docId,
                                          Object amount, Integer level, Long requestedBy, long hoursWaiting) {
        Map<String, Object> event = new HashMap<>();
        event.put("tenantId", tenantId);
        event.put("docType", docType);
        event.put("docId", docId);
        if ("PO".equals(docType)) event.put("poId", docId);
        if ("PR".equals(docType)) event.put("requisitionId", docId);
        event.put("totalAmount", amount);
        event.put("currentApprovalLevel", level != null ? level : 1);
        event.put("requestedBy", requestedBy != null ? requestedBy : 0L);
        event.put("createdBy", requestedBy != null ? requestedBy : 0L);
        event.put("hoursWaiting", hoursWaiting);
        event.put("occurredAt", LocalDateTime.now().toString());
        return event;
    }
}
