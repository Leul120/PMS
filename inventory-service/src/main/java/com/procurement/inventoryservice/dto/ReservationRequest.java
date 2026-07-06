package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReservationRequest {

    private Long itemId;

    private String itemCode;

    @NotNull(message = "quantity is required")
    @Min(value = 1, message = "quantity must be at least 1")
    private Integer quantity;

    private Long locationId;

    /** Optional external reference (e.g. requisition id). */
    private Long referenceId;

    private String notes;
}
