package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class PutawayRequest {
    @NotBlank
    private String itemCode;

    @NotNull
    @Positive
    private Integer quantity;

    @NotNull
    private Long fromLocationId;

    @NotNull
    private Long toLocationId;

    private String lotNumber;
    private java.util.List<String> serialNumbers;
    private String notes;
}
