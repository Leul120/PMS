package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseSupplyResponse {
    private Long id;
    private Long poId;
    private Long vendorId;
    private String status;
    private LocalDate expectedDate;
    private LocalDateTime createdAt;
    private List<Line> lines;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long id;
        private Long poId;
        private Long vendorId;
        private Long itemId;
        private String itemCode;
        private String itemName;
        private Integer qtyOrdered;
        private Integer qtyReceived;
        private Integer qtyCancelled;
        private Integer qtyRemaining;
        private BigDecimal unitCost;
        private String unit;
        private Long destinationLocationId;
        private LocalDate eta;
        private String status;
    }
}
