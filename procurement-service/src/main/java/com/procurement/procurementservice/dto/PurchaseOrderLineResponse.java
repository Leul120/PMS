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
public class PurchaseOrderLineResponse {
    private Long lineId;
    private String itemCode;
    private String itemName;
    private String description;
    private Integer quantity;
    private Integer receivedQuantity;
    private String unit;
    private BigDecimal unitPrice;
    private String category;
    private Integer lineNumber;
    private Long inventoryItemId;
    private Integer remainingReceiptQuantity;
    private BigDecimal lineTotal;
    private BigDecimal remainingReceiptValue;
}
