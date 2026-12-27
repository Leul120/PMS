package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PunchoutOrderMessageResponse {
    private Long sessionId;
    private Long requisitionId;
    private String requisitionNumber;
    private String redirectUrl;
    private String status;
}
