package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
public class WorkflowTransitionValidationResponse {
    private boolean allowed;
    private String transitionLabel;
    private List<String> missingDocumentCategories;
}
