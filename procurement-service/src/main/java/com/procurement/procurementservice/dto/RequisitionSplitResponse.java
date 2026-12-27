package com.procurement.procurementservice.dto;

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
public class RequisitionSplitResponse {
    private Long requisitionId;
    private String requisitionNumber;
    private Long rfqId;
    private List<Long> allocationIds;
    private List<SplitLineResult> items;
    private Integer totalQuantityAllocated;
    private BigDecimal estimatedValue;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SplitLineResult {
        private Long allocationId;
        private Long itemId;
        private String itemCode;
        private String itemName;
        private String category;
        private Integer quantity;
        private Integer remainingQuantity;
        private BigDecimal estimatedUnitPrice;
        private String unit;
        private Long inventoryItemId;
    }
}
