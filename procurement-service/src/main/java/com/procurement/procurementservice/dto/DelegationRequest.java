package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DelegationRequest {
    @NotNull
    private Long delegatorUserId;

    @NotNull
    private Long delegateUserId;

    @NotBlank
    private String delegatedRole;

    private String entityType;

    private LocalDateTime startsAt;

    private LocalDateTime endsAt;

    private String notes;
}
