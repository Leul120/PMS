package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

@Data
public class PickRequest {
    @NotBlank
    private String itemCode;

    @NotNull
    @Positive
    private Integer quantity;

    /** Pick-from location. Required for warehouse pick. */
    @NotNull
    private Long locationId;

    private String uom;
    private String lotNumber;
    private List<String> serialNumbers;
    private String notes;
    private String referenceType;
    private Long referenceId;
}
