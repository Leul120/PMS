package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ContractLineRequest {
    private String itemCode;

    @NotBlank
    private String itemName;

    private String description;

    @NotNull
    @Positive
    private Integer quantity;

    private String unit;

    @NotNull
    @Positive
    private BigDecimal unitPrice;

    /** Optional list / market price for savings tracking. */
    @Positive
    private BigDecimal baselineUnitPrice;

    private String category;

    private Long inventoryItemId;

    /** Present when amending an existing line. */
    private Long id;
}
