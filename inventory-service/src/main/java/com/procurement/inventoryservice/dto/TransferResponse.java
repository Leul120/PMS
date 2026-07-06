package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferResponse {
    private Long id;
    private Long tenantId;
    private String transferNumber;
    private Long fromLocationId;
    private Long toLocationId;
    private String status;
    private String notes;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime shippedAt;
    private LocalDateTime completedAt;
    private List<TransferLineResponse> lines;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TransferLineResponse {
        private Long id;
        private Long itemId;
        private String itemCode;
        private Integer quantity;
        private Integer shippedQuantity;
        private Integer receivedQuantity;
        private String lotNumber;
    }
}
