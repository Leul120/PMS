package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class KitComponentRequest {
    @NotBlank
    private String componentItemCode;

    @NotNull
    @Positive
    private Integer quantityPerKit;

    private String notes;
}
