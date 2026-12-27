package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class PunchoutSessionResponse {
    private Long sessionId;
    private String status;
    private LocalDateTime expiresAt;
    private Long draftRequisitionId;
    private String department;
    private String currency;
    private List<PunchoutCatalogItemResponse> cartPreview;
}
