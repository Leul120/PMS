package com.procurement.inventoryservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class PendingAdjustmentResponse {
    private Long id;
    private Long inventoryItemId;
    private String itemCode;
    private String itemName;
    private Integer quantityChange;
    private String reasonCode;
    private String notes;
    private Long locationId;
    private String status;
    private String approvalMode;
    private Integer currentApprovalLevel;
    private Integer requiredMaxLevel;
    private String requiredApproverRole;
    private Long requestedByUserId;
    private String requestedByRole;
    private Long approvedByUserId;
    private String approvedByRole;
    private String rejectionReason;
    private LocalDateTime createdAt;
    private LocalDateTime resolvedAt;
}
