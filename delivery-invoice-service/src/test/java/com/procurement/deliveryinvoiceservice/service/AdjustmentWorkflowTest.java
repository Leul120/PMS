package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.InvoiceAdjustmentRequest;
import com.procurement.deliveryinvoiceservice.dto.InvoiceCorrectionRequest;
import com.procurement.deliveryinvoiceservice.dto.RecordPaymentRequest;
import com.procurement.deliveryinvoiceservice.entity.Dispute;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAdjustment;
import com.procurement.deliveryinvoiceservice.entity.InvoiceCorrection;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.ThreeWayMatchRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import com.procurement.deliveryinvoiceservice.workflow.AdjustmentStatus;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdjustmentWorkflowTest {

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
        org.mockito.Mockito.lenient().when(invoiceAdjustmentRepository.save(any(InvoiceAdjustment.class))).thenAnswer(inv -> {
            InvoiceAdjustment a = inv.getArgument(0);
            if (a.getAdjustmentId() == null) a.setAdjustmentId(99L);
            return a;
        });
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createAdjustmentStaysPendingWithoutBalanceChange() {
        Invoice invoice = approvedInvoice(100);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        InvoiceAdjustmentRequest req = new InvoiceAdjustmentRequest();
        req.setType("CREDIT");
        req.setAmount(BigDecimal.valueOf(25));
        req.setReference("CN-1");
        req.setReason("Overcharge");

        InvoiceAdjustment saved = service.createAdjustment(10L, req, 5L);

        assertThat(saved.getStatus()).isEqualTo(AdjustmentStatus.PENDING);
        assertThat(invoice.getAdjustmentBalance()).isEqualByComparingTo("0");
    }

    @Test
    void approveAdjustmentAppliesBalance() {
        Invoice invoice = approvedInvoice(100);
        InvoiceAdjustment adjustment = pendingCredit(25);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceAdjustmentRepository.findById(99L)).thenReturn(Optional.of(adjustment));

        service.approveAdjustment(10L, 99L, 7L);

        assertThat(adjustment.getStatus()).isEqualTo(AdjustmentStatus.APPLIED);
        assertThat(invoice.getAdjustmentBalance()).isEqualByComparingTo("-25");
    }

    @Test
    void rejectAdjustmentDoesNotChangeBalance() {
        Invoice invoice = approvedInvoice(100);
        InvoiceAdjustment adjustment = pendingCredit(25);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceAdjustmentRepository.findById(99L)).thenReturn(Optional.of(adjustment));

        service.rejectAdjustment(10L, 99L, 7L);

        assertThat(adjustment.getStatus()).isEqualTo(AdjustmentStatus.REJECTED);
        assertThat(invoice.getAdjustmentBalance()).isEqualByComparingTo("0");
    }

    @Test
    void recordPaymentBlockedWhilePendingAdjustmentsExist() {
        Invoice invoice = approvedInvoice(100);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceAdjustmentRepository.existsByInvoiceIdAndStatus(10L, AdjustmentStatus.PENDING)).thenReturn(true);

        RecordPaymentRequest req = new RecordPaymentRequest();
        req.setAmount(BigDecimal.TEN);
        req.setMethod("WIRE");

        assertThatThrownBy(() -> service.recordPayment(10L, req, 1L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("pending credit/debit notes");
    }

    @Test
    void submitCorrectionMovesInvoiceToPending() {
        Invoice invoice = approvedInvoice(100);
        invoice.setStatus(InvoiceStatus.AWAITING_CORRECTION);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(invoiceCorrectionRepository.save(any(InvoiceCorrection.class))).thenAnswer(inv -> {
            InvoiceCorrection c = inv.getArgument(0);
            c.setCorrectionId(1L);
            return c;
        });

        InvoiceCorrectionRequest req = new InvoiceCorrectionRequest();
        req.setCorrectedAmount(BigDecimal.valueOf(90));
        req.setVendorInvoiceNumber("V-NEW");
        req.setReason("Supplier corrected pricing");

        InvoiceCorrection saved = service.submitCorrection(10L, req, 3L);

        assertThat(saved.getCorrectedAmount()).isEqualByComparingTo("90");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PENDING);
        assertThat(invoice.getInvoiceAmount()).isEqualByComparingTo("90");
        assertThat(invoice.getDiscrepancyFlag()).isFalse();
        verify(outboxService).enqueue(eq("invoice.correction.submitted"), any(), any());
    }

    private static Invoice approvedInvoice(int amount) {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(10L);
        invoice.setTenantId(1L);
        invoice.setPoId(20L);
        invoice.setVendorId(30L);
        invoice.setInvoiceAmount(BigDecimal.valueOf(amount));
        invoice.setAmountPaid(BigDecimal.ZERO);
        invoice.setAdjustmentBalance(BigDecimal.ZERO);
        invoice.setStatus(InvoiceStatus.APPROVED);
        return invoice;
    }

    private static InvoiceAdjustment pendingCredit(double amount) {
        InvoiceAdjustment adjustment = new InvoiceAdjustment();
        adjustment.setAdjustmentId(99L);
        adjustment.setInvoiceId(10L);
        adjustment.setTenantId(1L);
        adjustment.setType("CREDIT");
        adjustment.setAmount(BigDecimal.valueOf(amount));
        adjustment.setReference("CN-1");
        adjustment.setReason("Overcharge");
        adjustment.setStatus(AdjustmentStatus.PENDING);
        return adjustment;
    }
}
