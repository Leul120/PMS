package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequisitionItemResponse {
    private Long itemId;
    private String itemCode;
    private String itemName;
    private String description;
    private Integer quantity;
    private Integer allocatedQuantity;
    private Integer remainingQuantity;
    private String unit;
    private BigDecimal estimatedUnitPrice;
    private String category;
    private Long inventoryItemId;
}
