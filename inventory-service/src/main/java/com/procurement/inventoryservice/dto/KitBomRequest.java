package com.procurement.inventoryservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class KitBomRequest {
    @NotNull
    private Long kitItemId;

    @NotEmpty
    @Valid
    private List<KitComponentRequest> components;
}
