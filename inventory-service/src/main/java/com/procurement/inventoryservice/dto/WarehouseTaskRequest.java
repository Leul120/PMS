package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class WarehouseTaskRequest {
    @NotBlank
    private String type;

    private Integer priority;
    private Long locationId;
    private Long toLocationId;
    private String referenceType;
    private Long referenceId;
    private Long itemId;
    private String itemCode;
    private Integer quantity;
    private Long assignedTo;
    private String notes;
}
