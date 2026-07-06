package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LotStatusRequest {
    /** ACTIVE | QUARANTINE | HOLD | EXPIRED | RECALLED */
    @NotBlank
    private String status;

    private String reason;
}
