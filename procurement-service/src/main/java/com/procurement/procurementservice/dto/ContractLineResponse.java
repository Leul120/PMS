package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class ContractLineResponse {
    private Long id;
    private Integer lineNumber;
    private String itemCode;
    private String itemName;
    private String description;
    private Integer quantity;
    private Integer remainingQuantity;
    private String unit;
    private BigDecimal unitPrice;
    private BigDecimal baselineUnitPrice;
    private String category;
    private Long inventoryItemId;
    private BigDecimal lineTotal;
    /** (baseline − unitPrice) × quantity when baseline > unitPrice. */
    private BigDecimal potentialSavings;
}
