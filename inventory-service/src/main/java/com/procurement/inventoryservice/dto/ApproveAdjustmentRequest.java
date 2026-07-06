package com.procurement.inventoryservice.dto;

import lombok.Data;

@Data
public class ApproveAdjustmentRequest {
    private String decision; // APPROVED or REJECTED
    private String rejectionReason;
}
