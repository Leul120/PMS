package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PolicyRuleResponse {
    private Long id;
    private String name;
    private String ruleType;
    private String action;
    private boolean active;
    private Integer priority;
    private BigDecimal matchAmountMin;
    private BigDecimal matchAmountMax;
    private String matchCategory;
    private String matchDepartment;
    private String matchCostCenter;
    private Boolean requireContract;
    private String message;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
