package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ErpTestResult {
    private boolean ok;
    private long latencyMs;
    private String message;
    private Integer responseCode;
}
