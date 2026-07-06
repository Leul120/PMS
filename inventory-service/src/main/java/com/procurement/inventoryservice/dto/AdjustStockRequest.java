package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdjustStockRequest {

    @NotNull(message = "quantityChange is required")
    private Integer quantityChange;

    private String reasonCode;

    private String notes;

    private Long locationId;
}
