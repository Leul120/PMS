package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ErpConnectionResponse {
    private Long id;
    private String name;
    private String baseUrl;
    private String authType;
    private boolean apiKeyConfigured;
    private String username;
    private String format;
    private String deliveryMode;
    private boolean enabled;
    private boolean autoExportOnApprove;
    private LocalDateTime lastTestAt;
    private String lastTestStatus;
    private String lastTestMessage;
    private LocalDateTime updatedAt;
}
