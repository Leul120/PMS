package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ReasonCodeRequest {

    @NotBlank(message = "code is required")
    private String code;

    private String label;

    /** Comma-separated list of applicable MovementType values. */
    private String movementTypes;

    private boolean requiresApproval;

    private Boolean active;
}
