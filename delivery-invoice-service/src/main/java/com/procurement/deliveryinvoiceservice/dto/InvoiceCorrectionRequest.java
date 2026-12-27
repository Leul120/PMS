package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class InvoiceCorrectionRequest {
    @NotNull
    @Positive
    private BigDecimal correctedAmount;

    private String vendorInvoiceNumber;

    @NotBlank
    private String reason;

    /** Optional link to an already-uploaded SUPPLIER_INVOICE or E_INVOICE_XML document. */
    private Long documentId;
}
