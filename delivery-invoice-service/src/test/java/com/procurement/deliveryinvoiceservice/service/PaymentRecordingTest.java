package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.RecordPaymentRequest;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.InvoicePayment;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.ThreeWayMatchRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentRecordingTest {

    @Mock DeliveryRepository deliveryRepository;
    @Mock InvoiceRepository invoiceRepository;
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

    private final AtomicLong paymentIds = new AtomicLong(1);

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenant(1L);
        org.mockito.Mockito.lenient().when(invoicePaymentRepository.save(any(InvoicePayment.class))).thenAnswer(inv -> {
            InvoicePayment p = inv.getArgument(0);
            if (p.getPaymentId() == null) {
                p.setPaymentId(paymentIds.getAndIncrement());
            }
            return p;
        });
        org.mockito.Mockito.lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(invoiceAdjustmentRepository.existsByInvoiceIdAndStatus(any(), any())).thenReturn(false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void partialPaymentMovesToPartiallyPaid() {
        Invoice invoice = approvedInvoice(100);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        RecordPaymentRequest req = payment(40, "WIRE");
        service.recordPayment(10L, req, 99L);

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("40");
        assertThat(invoice.getOpenBalance()).isEqualByComparingTo("60");
        verify(outboxService).enqueue(eq("invoice.payment.recorded"), any(), any());
        verify(outboxService, never()).enqueue(eq("invoice.paid"), any(), any());
    }

    @Test
    void secondPaymentCanFullyPay() {
        Invoice invoice = approvedInvoice(100);
        invoice.setAmountPaid(new BigDecimal("40"));
        invoice.setStatus(InvoiceStatus.PARTIALLY_PAID);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        service.recordPayment(10L, payment(60, "CHEQUE"), 99L);

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("100");
        assertThat(invoice.getOpenBalance()).isEqualByComparingTo("0");
        verify(outboxService).enqueue(eq("invoice.payment.recorded"), any(), any());
        verify(outboxService).enqueue(eq("invoice.paid"), any(), any());
    }

    @Test
    void singleFullPaymentGoesStraightToPaid() {
        Invoice invoice = approvedInvoice(250);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        service.recordPayment(10L, payment(250, "CARD"), 5L);

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        verify(outboxService, times(1)).enqueue(eq("invoice.paid"), any(), any());
    }

    @Test
    void rejectsZeroOrNegativeAmount() {
        Invoice invoice = approvedInvoice(100);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.recordPayment(10L, payment(0, "WIRE"), 1L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("positive");
        assertThatThrownBy(() -> service.recordPayment(10L, payment(-5, "WIRE"), 1L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("positive");
    }

    @Test
    void rejectsAmountAboveOpenBalance() {
        Invoice invoice = approvedInvoice(100);
        invoice.setAmountPaid(new BigDecimal("80"));
        invoice.setStatus(InvoiceStatus.PARTIALLY_PAID);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.recordPayment(10L, payment(25, "WIRE"), 1L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("exceeds open balance");
    }

    @Test
    void rejectsPaymentOnPendingInvoice() {
        Invoice invoice = approvedInvoice(100);
        invoice.setStatus(InvoiceStatus.PENDING);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.recordPayment(10L, payment(10, "WIRE"), 1L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Cannot record payment");
    }

    @Test
    void markPaidRecordsRemainingBalance() {
        Invoice invoice = approvedInvoice(100);
        invoice.setAmountPaid(new BigDecimal("30"));
        invoice.setStatus(InvoiceStatus.PARTIALLY_PAID);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        ArgumentCaptor<InvoicePayment> payCap = ArgumentCaptor.forClass(InvoicePayment.class);
        service.markInvoicePaid(10L, 7L);

        verify(invoicePaymentRepository).save(payCap.capture());
        assertThat(payCap.getValue().getAmount()).isEqualByComparingTo("70");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    private static Invoice approvedInvoice(int amount) {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(10L);
        invoice.setTenantId(1L);
        invoice.setPoId(20L);
        invoice.setVendorId(30L);
        invoice.setInvoiceAmount(BigDecimal.valueOf(amount));
        invoice.setAmountPaid(BigDecimal.ZERO);
        invoice.setStatus(InvoiceStatus.APPROVED);
        return invoice;
    }

    private static RecordPaymentRequest payment(double amount, String method) {
        RecordPaymentRequest req = new RecordPaymentRequest();
        req.setAmount(BigDecimal.valueOf(amount));
        req.setMethod(method);
        req.setReference("REF-1");
        return req;
    }
}
