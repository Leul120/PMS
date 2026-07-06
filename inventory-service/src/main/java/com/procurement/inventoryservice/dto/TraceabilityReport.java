package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TraceabilityReport {
    private String queryType; // LOT | SERIAL
    private String queryValue;
    @Builder.Default
    private List<LotLine> lots = new ArrayList<>();
    @Builder.Default
    private List<SerialLine> serials = new ArrayList<>();
    @Builder.Default
    private List<MovementLine> movements = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotLine {
        private Long id;
        private String itemCode;
        private String lotNumber;
        private Long locationId;
        private Integer quantity;
        private String status;
        private LocalDate expiryDate;
        private LocalDate receivedDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SerialLine {
        private Long id;
        private String itemCode;
        private String serial;
        private Long locationId;
        private String status;
        private String referenceType;
        private Long referenceId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MovementLine {
        private Long id;
        private String itemCode;
        private String movementType;
        private Integer quantityDelta;
        private Long locationId;
        private String lotNumber;
        private String serialNumber;
        private String referenceType;
        private Long referenceId;
        private LocalDateTime createdAt;
    }
}
