package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowStepDto {
    private Integer stepOrder;
    private String approverRole;
    private BigDecimal triggerMinAmount;
    private String label;
    private String matchDepartment;
    private String matchCategory;
    private String matchCostCenter;
}
