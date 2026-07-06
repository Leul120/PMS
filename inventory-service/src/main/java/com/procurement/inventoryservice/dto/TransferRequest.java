package com.procurement.inventoryservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class TransferRequest {

    @NotNull(message = "fromLocationId is required")
    private Long fromLocationId;

    @NotNull(message = "toLocationId is required")
    private Long toLocationId;

    private String notes;

    @NotEmpty(message = "At least one transfer line is required")
    @Valid
    private List<TransferLineRequest> lines;

    /**
     * When true (default), draft is shipped and received immediately (legacy behavior).
     * When false, creates DRAFT only — call /ship then /receive.
     */
    private Boolean completeImmediately;
}
