package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class InvoiceRequest {
    @NotNull
    private Long poId;

    @NotNull
    @Positive
    private BigDecimal invoiceAmount;

    @NotNull
    private Long vendorId;

    private String vendorInvoiceNumber;
    private LocalDate dueDate;
    private String currency;
    private String description;

    /** Optional for backwards compatibility; required for line-level matching workflows. */
    @jakarta.validation.Valid
    private List<InvoiceLineRequest> lines;
}
