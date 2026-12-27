package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.CreatePaymentBatchRequest;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.PaymentBatch;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.repository.DeliveryLineRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceLineRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.PaymentBatchItemRepository;
import com.procurement.deliveryinvoiceservice.repository.PaymentBatchRepository;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentBatchWorkflowTest {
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
    @Mock PaymentBatchRepository paymentBatchRepository;
    @Mock PaymentBatchItemRepository paymentBatchItemRepository;
    @InjectMocks DeliveryInvoiceService service;

    @BeforeEach void setUp() { TenantContext.setCurrentTenant(7L); }
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test
    void createsDraftBatchFromApprovedOpenInvoice() {
        Invoice invoice = invoice(10L, "USD", "125.00");
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(paymentBatchRepository.save(any(PaymentBatch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentBatch batch = service.createPaymentBatch(batchRequest(List.of(10L)), 3L);

        assertThat(batch.getStatus()).isEqualTo("DRAFT");
        assertThat(batch.getCurrency()).isEqualTo("USD");
        assertThat(batch.getTotalAmount()).isEqualByComparingTo("125.00");
        assertThat(batch.getItems()).hasSize(1);
    }

    @Test
    void rejectsMixedCurrencyBatch() {
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice(10L, "USD", "125.00")));
        when(invoiceRepository.findById(11L)).thenReturn(Optional.of(invoice(11L, "EUR", "50.00")));

        assertThatThrownBy(() -> service.createPaymentBatch(batchRequest(List.of(10L, 11L)), 3L))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("same currency");
    }

    private static CreatePaymentBatchRequest batchRequest(List<Long> invoiceIds) {
        CreatePaymentBatchRequest request = new CreatePaymentBatchRequest();
        request.setInvoiceIds(invoiceIds);
        request.setScheduledPaymentDate(LocalDate.now());
        return request;
    }

    private static Invoice invoice(Long id, String currency, String amount) {
        Invoice invoice = new Invoice();
        invoice.setInvoiceId(id);
        invoice.setTenantId(7L);
        invoice.setStatus(InvoiceStatus.APPROVED);
        invoice.setCurrency(currency);
        invoice.setInvoiceAmount(new BigDecimal(amount));
        invoice.setAmountPaid(BigDecimal.ZERO);
        return invoice;
    }
}
