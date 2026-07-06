package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BarcodeLookupResponse {
    private Long itemId;
    private String itemCode;
    private String barcode;
    private String name;
    private String unit;
    private String baseUom;
    private String itemType;
    private String trackingMode;
    private Integer quantityOnHand;
    private Integer available;
    private Long defaultLocationId;
    private List<StockPositionResponse> positions;
}
