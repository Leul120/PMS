package com.procurement.inventoryservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class ReturnResponse {
    private Long id;
    private String returnNumber;
    private String status;
    private Long locationId;
    private String referenceType;
    private Long referenceId;
    private String reasonCode;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime receivedAt;
    private List<Line> lines;

    @Data
    @Builder
    public static class Line {
        private Long id;
        private String itemCode;
        private Integer quantity;
        private String lotNumber;
        private String serialNumber;
    }
}
