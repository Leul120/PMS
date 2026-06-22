package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeOrderResponse {
    private Long id;
    private Long purchaseOrderId;
    private String poNumber;
    private Integer changeNumber;
    private String status;
    private String reason;
    private Long proposedVendorId;
    private BigDecimal proposedTotalAmount;
    private LocalDate proposedExpectedDeliveryDate;
    private String proposedCostCenter;
    private String proposedGlAccount;
    private Long createdBy;
    private LocalDateTime createdAt;
    private Long approvedBy;
    private LocalDateTime approvedAt;
    private LocalDateTime appliedAt;
    private Integer currentApprovalLevel;
    private String requiredApproverRole;
    private WorkflowContextDto workflowContext;
}
