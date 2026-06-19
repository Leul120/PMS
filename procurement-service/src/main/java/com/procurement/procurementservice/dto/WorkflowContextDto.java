package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class WorkflowContextDto {
    private String entityType;
    private String workflowName;
    /** SEQUENTIAL | TIER | PARALLEL */
    private String approvalMode;
    private Integer currentLevel;
    private Integer requiredMaxLevel;
    private String requiredApproverRole;
    /** For PARALLEL mode: roles still outstanding. */
    private List<String> pendingApproverRoles;
    private List<WorkflowStepDto> applicableSteps;
    private boolean autoApproved;
}
