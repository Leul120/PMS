package com.procurement.procurementservice.dto;

import lombok.Data;
import java.util.List;

@Data
public class WorkflowTransitionDto {
    private Long id;
    private String fromState;
    private String toState;
    private String label;
  private String actionKey;
  private String templateKey;
  private String stampKey;
    private String actionRole;
    private String notifyRoles;
  private String instructions;
  private String signatureRules;
    private List<WorkflowDocumentRequirementDto> requiredDocuments;
}
