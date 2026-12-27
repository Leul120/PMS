package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ErpExportJobResponse {
    private Long id;
    private Long poId;
    private Long connectionId;
    private String status;
    private Integer responseCode;
    private String responseBody;
    private int attemptCount;
    private String lastError;
    private String idempotencyKey;
    private LocalDateTime createdAt;
    private LocalDateTime sentAt;
}
