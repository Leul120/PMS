package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApprovalDecisionRequest {
    /** Mandatory decision evidence, especially for rejections and overrides. */
    @NotBlank
    private String comment;
}
