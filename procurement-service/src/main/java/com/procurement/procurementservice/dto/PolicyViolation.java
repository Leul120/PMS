package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PolicyViolation {
    private Long ruleId;
    private String ruleName;
    private String ruleType;
    /** BLOCK | WARN | HOLD */
    private String action;
    private String message;
}
