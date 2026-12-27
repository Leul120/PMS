package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class InvoiceLineRequest {
    private Long poLineId;
    private Long deliveryLineId;

    @NotBlank
    private String itemCode;

    private String description;

    @NotNull @Positive
    private BigDecimal quantity;

    @NotNull @Positive
    private BigDecimal unitPrice;

    /** If omitted, the service derives it from quantity × unit price. */
    private BigDecimal lineAmount;

    private BigDecimal taxAmount;
}
