package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RecordPaymentRequest {
    @NotNull
    @Positive
    private BigDecimal amount;

    /** WIRE | CHEQUE | CARD | OTHER */
    @NotBlank
    private String method;

    private String reference;
    private String notes;
}
