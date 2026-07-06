package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class UomConversionRequest {
    @NotNull
    private Long itemId;

    @NotBlank
    private String fromUom;

    @NotBlank
    private String toUom;

    /** Multiply fromUom qty by this to get toUom qty. E.g. CASE→EA factor 12. */
    @NotNull
    @Positive
    private BigDecimal factor;
}
