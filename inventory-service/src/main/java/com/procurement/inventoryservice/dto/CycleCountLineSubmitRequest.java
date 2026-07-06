package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CycleCountLineSubmitRequest {

    @NotNull(message = "lineId is required")
    private Long lineId;

    @NotNull(message = "countedQuantity is required")
    private Integer countedQuantity;

    private String lotNumber;
    private String serialNumber;
}
