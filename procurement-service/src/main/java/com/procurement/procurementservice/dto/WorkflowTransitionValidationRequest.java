package com.procurement.procurementservice.dto;

import lombok.Data;

@Data
public class WorkflowTransitionValidationRequest {
    private String entityType;
    private Long entityId;
    private String fromState;
    private String toState;
    private String comments;
}
