package com.procurement.inventoryservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class CycleCountSubmitRequest {

    @NotEmpty(message = "At least one counted line is required")
    @Valid
    private List<CycleCountLineSubmitRequest> lines;
}
