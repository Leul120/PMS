package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowDefinitionDto {
    private Long id;
    private String entityType;
    private String name;
    private boolean active;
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
