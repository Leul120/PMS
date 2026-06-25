package com.procurement.procurementservice.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseOrderLineRequest {
    private String itemCode;

    private String itemName;

    private String description;

    private Integer quantity;

    private String unit;

    private BigDecimal unitPrice;

    private String category;

    private Long inventoryItemId;
}
