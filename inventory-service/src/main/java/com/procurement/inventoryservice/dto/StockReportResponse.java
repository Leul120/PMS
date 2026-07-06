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
public class StockReportResponse {
    private String reportType;
    private List<Line> lines;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long itemId;
        private String itemCode;
        private String name;
        private String category;
        private Integer quantity;
        private Integer available;
        private Integer onOrder;
        private Integer projectedAvailable;
        private Integer daysSinceMovement;
        private String abcClass;
        private Double annualUsage;
        private Double valueShare;
        private Integer reorderPoint;
        private Integer safetyStock;
        private Integer leadTimeDays;
        private Integer reorderQuantity;
        private Integer suggestedOrderQty;
        private String reason;
    }
}
