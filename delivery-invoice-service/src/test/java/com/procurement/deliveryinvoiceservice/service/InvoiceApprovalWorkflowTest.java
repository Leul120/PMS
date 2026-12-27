package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.ApprovalAssignmentRequest;
import com.procurement.deliveryinvoiceservice.dto.ApprovalDecisionRequest;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.repository.DeliveryLineRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceLineRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.ThreeWayMatchRepository;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceApprovalWorkflowTest {
    @Mock DeliveryRepository deliveryRepository;
    @Mock DeliveryLineRepository deliveryLineRepository;
    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceLineRepository invoiceLineRepository;
    @Mock InvoicePaymentRepository invoicePaymentRepository;
    @Mock ThreeWayMatchRepository threeWayMatchRepository;
    @Mock DisputeRepository disputeRepository;
    @Mock OutboxService outboxService;
    @Mock ProcurementClient procurementClient;
    @Mock MatchToleranceService matchToleranceService;
    @Mock InvoiceAuditService invoiceAuditService;
    @Mock InvoiceControlService invoiceControlService;
    @Mock InvoiceAdjustmentRepository invoiceAdjustmentRepository;
    @Mock InvoiceCorrectionRepository invoiceCorrectionRepository;
    @Mock InvoiceDocumentService invoiceDocumentService;
    @InjectMocks DeliveryInvoiceService service;

    @Test
    void assignedApproverCanApproveInvoice() {
        Invoice invoice = pendingApprovalInvoice();
        invoice.setAssignedApproverId(55L);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Invoice approved = service.approveInvoice(10L, decision("Receipt and invoice verified"), 55L);

        assertThat(approved.getStatus()).isEqualTo(InvoiceStatus.APPROVED);
    }

    @Test
    void preventsOtherUsersApprovingAssignedInvoice() {
        Invoice invoice = pendingApprovalInvoice();
        invoice.setAssignedApproverId(55L);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.approveInvoice(10L, decision("approve"), 88L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("another approver");
    }

    @Test
    void assignmentSetsApproverAndSlaDueDate() {
        Invoice invoice = pendingApprovalInvoice();
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ApprovalAssignmentRequest request = new ApprovalAssignmentRequest();
        request.setApproverId(55L);
        request.setDueDate(LocalDate.of(2026, 8, 1));

        Invoice assigned = service.assignApproval(10L, request, 7L);

        assertThat(assigned.getAssignedApproverId()).isEqualTo(55L);
        assertThat(assigned.getApprovalDueAt()).isEqualTo(LocalDate.of(2026, 8, 1));
    }

    private static Invoice pendingApprovalInvoice() {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(10L);
        invoice.setTenantId(1L);
        invoice.setStatus(InvoiceStatus.PENDING_APPROVAL);
        return invoice;
    }

    private static ApprovalDecisionRequest decision(String comment) {
        ApprovalDecisionRequest request = new ApprovalDecisionRequest();
        request.setComment(comment);
        return request;
    }
}
