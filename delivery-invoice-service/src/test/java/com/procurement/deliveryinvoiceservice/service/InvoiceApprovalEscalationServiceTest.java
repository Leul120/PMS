package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceApprovalEscalationServiceTest {
    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceAuditService invoiceAuditService;
    @Mock OutboxService outboxService;
    @InjectMocks InvoiceApprovalEscalationService service;

    @Test
    void escalatesOverdueInvoiceOnceAndUsesItsTenantForTheOutboxEvent() {
        Invoice invoice = overdueInvoice();
        when(invoiceRepository.findByStatusAndApprovalDueAtBeforeOrderByApprovalDueAtAsc(
            eq(InvoiceStatus.PENDING_APPROVAL), any(LocalDate.class))).thenReturn(List.of(invoice));

        service.escalateOverdueApprovals();

        assertThat(invoice.getApprovalEscalatedAt()).isNotNull();
        verify(invoiceRepository).save(invoice);
        verify(outboxService).enqueueForTenant(eq(7L), eq("invoice.approval.overdue"), eq("10"), any());
    }

    @Test
    void doesNotRepeatAnAlreadyEscalatedInvoice() {
        Invoice invoice = overdueInvoice();
        invoice.setApprovalEscalatedAt(LocalDateTime.now().minusHours(1));
        when(invoiceRepository.findByStatusAndApprovalDueAtBeforeOrderByApprovalDueAtAsc(
            eq(InvoiceStatus.PENDING_APPROVAL), any(LocalDate.class))).thenReturn(List.of(invoice));

        service.escalateOverdueApprovals();

        verify(invoiceRepository, never()).save(invoice);
        verify(outboxService, never()).enqueueForTenant(any(), any(), any(), any());
    }

    private static Invoice overdueInvoice() {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(10L);
        invoice.setTenantId(7L);
        invoice.setStatus(InvoiceStatus.PENDING_APPROVAL);
        invoice.setApprovalDueAt(LocalDate.now().minusDays(1));
        return invoice;
    }
}
