package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PunchoutSupplierConnectionRequest {
    @NotBlank
    private String name;

    private String supplierPunchoutUrl;

    private String fromIdentity;

    private String toIdentity;

    /** When blank on update, existing secret is kept. */
    private String sharedSecret;

    /** STUB | HTTP */
    private String deliveryMode = "STUB";

    private boolean enabled;
}
