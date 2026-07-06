package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockMovementResponse {
    private Long id;
    private Long tenantId;
    private Long itemId;
    private String itemCode;
    private Long locationId;
    private String movementType;
    private Integer quantityDelta;
    private Integer quantityBefore;
    private Integer quantityAfter;
    private Integer reservedBefore;
    private Integer reservedAfter;
    private String referenceType;
    private Long referenceId;
    private String reasonCode;
    private String notes;
    private Long performedBy;
    private String lotNumber;
    private String serialNumber;
    private LocalDateTime createdAt;
}
