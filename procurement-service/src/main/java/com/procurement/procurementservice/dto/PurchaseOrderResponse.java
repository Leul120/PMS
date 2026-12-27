package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseOrderResponse {
    private Long poId;
    // Alias for frontend compatibility
    private Long id;
    private String poNumber;
    private Long rfqId;
    private Long contractId;
    private Long vendorId;
    private String vendorName;
    private BigDecimal totalAmount;
    private Long managerId;
    private String status;
    private LocalDate issueDate;
    // Alias for frontend compatibility
    private LocalDate createdAt;
    private LocalDate expectedDeliveryDate;
    // Alias for frontend compatibility
    private LocalDate deliveryDate;
    private Long approvedBy;
    private LocalDate approvalDate;
    private Long requisitionId;
    private Long bidId;
    private String department;
    private String costCenter;
    private String glAccount;
    private String currency;
    private LocalDate acknowledgedAt;
    private Long acknowledgedBy;
    private List<PurchaseOrderLineResponse> lines;
    /** Sum of ordered line quantities. */
    private Integer orderedQuantity;
    /** Sum of received line quantities. */
    private Integer receivedQuantity;
    private Integer currentApprovalLevel;
    private String requiredApproverRole;
    private WorkflowContextDto workflowContext;
    private List<ApprovalHistoryResponse> approvalHistory;
}
