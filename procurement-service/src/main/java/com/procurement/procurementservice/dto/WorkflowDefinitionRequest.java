package com.procurement.procurementservice.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class WorkflowDefinitionRequest {
    private String entityType;
    private String name;
    private Boolean active;
    private BigDecimal autoApproveBelowAmount;
    /** SEQUENTIAL | TIER | PARALLEL */
    private String approvalMode;
    private Integer remindAfterHours;
    private Integer escalateAfterHours;
    private String escalateToRole;
    private List<WorkflowStepDto> steps;
    private List<WorkflowStateDto> states;
    private List<WorkflowTransitionDto> transitions;
}
