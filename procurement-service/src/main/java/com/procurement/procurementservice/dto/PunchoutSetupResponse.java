package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutSetupResponse {
    private Long sessionId;
    private String sessionToken;
    /** Hosted catalog URL or launch page for external Form POST / stub. */
    private String punchoutUrl;
    private LocalDateTime expiresAt;

    /** HOSTED | EXTERNAL */
    private String mode;
    private String supplierPunchoutUrl;
    private String setupCxml;
    /** True when EXTERNAL uses local simulate page (no live supplier). */
    private Boolean stub;
    /** Public API URL suppliers should POST PunchOutOrderMessage to. */
    private String browserFormPostUrl;
}
