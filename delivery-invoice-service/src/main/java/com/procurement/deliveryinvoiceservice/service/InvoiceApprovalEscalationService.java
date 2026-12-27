package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.event.InvoiceApprovalOverdueEvent;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Escalates each breached approval SLA once; notification delivery is handled through the outbox. */
@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceApprovalEscalationService {
    private final InvoiceRepository invoiceRepository;
    private final InvoiceAuditService invoiceAuditService;
    private final OutboxService outboxService;

    @Scheduled(fixedDelayString = "${delivery.approval-escalation.poll-ms:3600000}")
    @Transactional
    public void escalateOverdueApprovals() {
        List<Invoice> overdue = invoiceRepository.findByStatusAndApprovalDueAtBeforeOrderByApprovalDueAtAsc(
            InvoiceStatus.PENDING_APPROVAL, LocalDate.now());
        for (Invoice invoice : overdue) {
            if (invoice.getApprovalEscalatedAt() != null) {
                continue;
            }
            LocalDateTime escalatedAt = LocalDateTime.now();
            invoice.setApprovalEscalatedAt(escalatedAt);
            invoiceRepository.save(invoice);
            invoiceAuditService.record(invoice, "APPROVAL_SLA_ESCALATED", invoice.getStatus(), invoice.getStatus(),
                "approvalDue=" + invoice.getApprovalDueAt() + ", assignedApprover=" + invoice.getAssignedApproverId());
            outboxService.enqueueForTenant(invoice.getTenantId(), "invoice.approval.overdue",
                String.valueOf(invoice.getInvoiceId()), InvoiceApprovalOverdueEvent.builder()
                    .tenantId(invoice.getTenantId())
                    .invoiceId(invoice.getInvoiceId())
                    .poId(invoice.getPoId())
                    .vendorId(invoice.getVendorId())
                    .assignedApproverId(invoice.getAssignedApproverId())
                    .invoiceAmount(invoice.getInvoiceAmount())
                    .currency(invoice.getCurrency())
                    .approvalDueAt(invoice.getApprovalDueAt())
                    .escalatedAt(escalatedAt)
                    .build());
            log.warn("Approval SLA escalated for invoice {} in tenant {}", invoice.getInvoiceId(), invoice.getTenantId());
        }
    }
}
