package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class PunchoutCatalogItemResponse {
    private String supplierPartId;
    private String name;
    private String description;
    private String unit;
    private BigDecimal unitPrice;
    private String currency;
    private String category;
    private Long inventoryItemId;
}
