package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValuationReportResponse {
    private String valuationMethod;
    private BigDecimal totalInventoryValue;
    private List<ValuationLineResponse> lines;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ValuationLineResponse {
        private Long itemId;
        private String itemCode;
        private String name;
        private Integer quantityOnHand;
        private BigDecimal unitCost;
        private BigDecimal extendedValue;
        private String costingBasis;
    }
}
