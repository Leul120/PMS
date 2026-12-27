package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class InvoiceApprovalRuleRequest {
    @NotBlank private String name;
    private BigDecimal minimumAmount;
    private BigDecimal maximumAmount;
    private String department;
    private String costCenter;
    private String category;
    private String vendorRisk;
    private Long approverUserId;
    private String approverRole;
    private Integer priority;
    private Boolean active;
}
