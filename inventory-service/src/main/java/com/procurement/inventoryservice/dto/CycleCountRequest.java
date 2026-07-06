package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CycleCountRequest {

    @NotNull(message = "locationId is required")
    private Long locationId;
}
