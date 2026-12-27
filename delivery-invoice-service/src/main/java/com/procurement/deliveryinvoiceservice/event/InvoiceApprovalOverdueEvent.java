package com.procurement.deliveryinvoiceservice.event;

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
public class InvoiceApprovalOverdueEvent {
    private Long tenantId;
    private Long invoiceId;
    private Long poId;
    private Long vendorId;
    private Long assignedApproverId;
    private BigDecimal invoiceAmount;
    private String currency;
    private LocalDate approvalDueAt;
    private LocalDateTime escalatedAt;
}
