package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DelegationResponse {
    private Long id;
    private Long delegatorUserId;
    private Long delegateUserId;
    private String delegatedRole;
    private String entityType;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private boolean active;
    private String notes;
    private LocalDateTime createdAt;
}
