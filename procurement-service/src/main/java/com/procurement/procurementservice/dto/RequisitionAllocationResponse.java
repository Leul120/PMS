package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequisitionAllocationResponse {
    private Long allocationId;
    private Long requisitionId;
    private Long requisitionItemId;
    private Long rfqId;
    private Integer quantityAllocated;
    private Long allocatedBy;
    private LocalDateTime allocatedAt;
    private String itemCode;
    private String itemName;
}
