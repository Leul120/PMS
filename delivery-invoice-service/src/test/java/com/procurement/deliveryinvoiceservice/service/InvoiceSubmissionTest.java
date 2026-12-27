package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.InvoiceLineRequest;
import com.procurement.deliveryinvoiceservice.dto.InvoiceRequest;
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
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceSubmissionTest {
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

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenant(7L);
        when(procurementClient.getPurchaseOrderById(20L)).thenReturn(Map.of("vendorId", 30L));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void blocksDuplicateSupplierInvoiceNumberWithinTenantAndVendor() {
        InvoiceRequest request = baseRequest();
        when(invoiceRepository.existsByTenantIdAndVendorIdAndVendorInvoiceNumber(7L, 30L, "SUP-100"))
            .thenReturn(true);

        assertThatThrownBy(() -> service.submitInvoice(request))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Duplicate invoice number");

        verify(invoiceRepository, never()).save(any());
    }

    @Test
    void acceptsLineInvoiceOnlyWhenHeaderEqualsLinesPlusTax() {
        InvoiceRequest request = baseRequest();
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        request.setInvoiceAmount(new BigDecimal("115"));
        InvoiceLineRequest line = new InvoiceLineRequest();
        line.setItemCode("PAPER-A4");
        line.setQuantity(new BigDecimal("10"));
        line.setUnitPrice(new BigDecimal("10"));
        line.setTaxAmount(new BigDecimal("15"));
        request.setLines(List.of(line));

        Invoice invoice = service.submitInvoice(request);

        assertThat(invoice.getLines()).hasSize(1);
        assertThat(invoice.getLines().get(0).getLineAmount()).isEqualByComparingTo("100");
        assertThat(invoice.getLines().get(0).getTaxAmount()).isEqualByComparingTo("15");
        verify(invoiceRepository).existsByTenantIdAndVendorIdAndVendorInvoiceNumber(7L, 30L, "SUP-100");
    }

    @Test
    void rejectsInvoiceForAnotherSuppliersPurchaseOrder() {
        InvoiceRequest request = baseRequest();
        when(procurementClient.getPurchaseOrderById(20L)).thenReturn(Map.of("vendorId", 99L));

        assertThatThrownBy(() -> service.submitInvoice(request))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("does not match");
    }

    private static InvoiceRequest baseRequest() {
        InvoiceRequest request = new InvoiceRequest();
        request.setPoId(20L);
        request.setVendorId(30L);
        request.setInvoiceAmount(new BigDecimal("100"));
        request.setVendorInvoiceNumber("SUP-100");
        return request;
    }
}
