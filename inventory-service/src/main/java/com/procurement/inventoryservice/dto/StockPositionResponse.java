package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockPositionResponse {
    private Long id;
    private Long itemId;
    private String itemCode;
    private Long locationId;
    private String locationCode;
    private String locationName;
    private Integer onHand;
    private Integer reserved;
    private Integer available;
}
