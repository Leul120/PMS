package com.procurement.inventoryservice.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class RfScanResponse {
    private String step;
    private String message;
    private boolean complete;
    private Long taskId;
    private Long packId;
    private Long waveId;
    private Map<String, Object> lookup;
    private List<Map<String, Object>> nextHints;
}
