package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutLaunchResponse {
    private String sessionToken;
    private String mode;
    private boolean stub;
    private String supplierPunchoutUrl;
    private String setupCxml;
    private String browserFormPostUrl;
    private String returnUrl;
}
