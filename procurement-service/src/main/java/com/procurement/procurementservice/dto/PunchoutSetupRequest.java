package com.procurement.procurementservice.dto;

import lombok.Data;

@Data
public class PunchoutSetupRequest {
    private String department;
    private String costCenter;
    private String glAccount;
    private String currency;
    private String returnUrl;
    private String buyerCookie;

    /** HOSTED (default) | EXTERNAL */
    private String mode;

    /** Optional; defaults to the tenant punchout supplier connection. */
    private Long connectionId;
}
