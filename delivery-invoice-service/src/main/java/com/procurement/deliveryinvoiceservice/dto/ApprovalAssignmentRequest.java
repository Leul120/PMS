package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ApprovalAssignmentRequest {
    @NotNull
    private Long approverId;

    /** Optional; the configured three-business-day SLA is used when omitted. */
    private LocalDate dueDate;
}
