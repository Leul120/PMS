package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.ResolutionRequest;
import com.procurement.deliveryinvoiceservice.entity.Dispute;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.ThreeWayMatchRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DisputeResolveWorkflowTest {

    @Mock DeliveryRepository deliveryRepository;
    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceAdjustmentRepository invoiceAdjustmentRepository;
    @Mock InvoiceCorrectionRepository invoiceCorrectionRepository;
    @Mock InvoicePaymentRepository invoicePaymentRepository;
    @Mock ThreeWayMatchRepository threeWayMatchRepository;
    @Mock DisputeRepository disputeRepository;
    @Mock OutboxService outboxService;
    @Mock ProcurementClient procurementClient;
    @Mock MatchToleranceService matchToleranceService;
    @Mock InvoiceAuditService invoiceAuditService;
    @Mock InvoiceControlService invoiceControlService;
    @Mock InvoiceDocumentService invoiceDocumentService;

    @InjectMocks DeliveryInvoiceService service;

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenant(1L);
        org.mockito.Mockito.lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(disputeRepository.save(any(Dispute.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void requestCorrectionMovesInvoiceToAwaitingCorrection() {
        Invoice invoice = disputedInvoice();
        Dispute dispute = openDispute("41");
        when(disputeRepository.findById(5L)).thenReturn(Optional.of(dispute));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        ResolutionRequest req = new ResolutionRequest();
        req.setResolution("Ask supplier to revise amount");
        req.setOutcome("REQUEST_CORRECTION");

        service.resolveDispute(5L, req, 8L);

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.AWAITING_CORRECTION);
        assertThat(dispute.getStatus()).isEqualTo("RESOLVED");
        verify(outboxService).enqueue(eq("dispute.resolved"), any(), any());
    }

    @Test
    void rejectWithoutEvidenceFails() {
        Invoice invoice = disputedInvoice();
        Dispute dispute = openDispute(null);
        when(disputeRepository.findById(5L)).thenReturn(Optional.of(dispute));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceDocumentService.countByType(10L, "DISPUTE_EVIDENCE")).thenReturn(0L);

        ResolutionRequest req = new ResolutionRequest();
        req.setResolution("Rejecting");
        req.setOutcome("REJECT_INVOICE");

        assertThatThrownBy(() -> service.resolveDispute(5L, req, 8L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Dispute evidence is required");
    }

    @Test
    void approveWithoutEvidenceSucceeds() {
        Invoice invoice = disputedInvoice();
        Dispute dispute = openDispute(null);
        when(disputeRepository.findById(5L)).thenReturn(Optional.of(dispute));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        ResolutionRequest req = new ResolutionRequest();
        req.setResolution("Accepted after review");
        req.setOutcome("APPROVE_INVOICE");

        service.resolveDispute(5L, req, 8L);

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.APPROVED);
        assertThat(invoice.getDiscrepancyFlag()).isFalse();
    }

    @Test
    void disputeInvoiceCreatesDisputeWithEvidenceIds() {
        Invoice invoice = approvedInvoice();
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(disputeRepository.save(any(Dispute.class))).thenAnswer(inv -> {
            Dispute d = inv.getArgument(0);
            d.setDisputeId(77L);
            return d;
        });

        service.disputeInvoice(10L, "Price mismatch", List.of(41L, 42L), 3L, "OFFICER");

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.DISPUTED);
        verify(invoiceDocumentService).validateEvidenceDocuments(10L, List.of(41L, 42L));
        verify(disputeRepository).save(any(Dispute.class));
        verify(outboxService).enqueue(eq("dispute.raised"), any(), any());
    }

    private static Invoice disputedInvoice() {
        Invoice invoice = approvedInvoice();
        invoice.setStatus(InvoiceStatus.DISPUTED);
        invoice.setDiscrepancyFlag(true);
        return invoice;
    }

    private static Invoice approvedInvoice() {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(10L);
        invoice.setTenantId(1L);
        invoice.setPoId(20L);
        invoice.setVendorId(30L);
        invoice.setInvoiceAmount(BigDecimal.valueOf(100));
        invoice.setAmountPaid(BigDecimal.ZERO);
        invoice.setAdjustmentBalance(BigDecimal.ZERO);
        invoice.setStatus(InvoiceStatus.APPROVED);
        return invoice;
    }

    private static Dispute openDispute(String evidenceIds) {
        Dispute dispute = new Dispute();
        dispute.setDisputeId(5L);
        dispute.setTenantId(1L);
        dispute.setInvoiceId(10L);
        dispute.setPoId(20L);
        dispute.setStatus("OPEN");
        dispute.setEvidenceDocumentIds(evidenceIds);
        return dispute;
    }
}
