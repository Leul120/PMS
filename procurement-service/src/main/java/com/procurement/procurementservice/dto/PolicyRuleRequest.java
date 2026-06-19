package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PolicyRuleRequest {
    @NotBlank
    private String name;

    @NotBlank
    private String ruleType;

    @NotBlank
    private String action;

    private Boolean active;

    private Integer priority;

    private BigDecimal matchAmountMin;

    private BigDecimal matchAmountMax;

    private String matchCategory;

    private String matchDepartment;

    private String matchCostCenter;

    private Boolean requireContract;

    private String message;
}
