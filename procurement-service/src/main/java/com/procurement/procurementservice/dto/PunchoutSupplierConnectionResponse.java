package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutSupplierConnectionResponse {
    private Long id;
    private String name;
    private String supplierPunchoutUrl;
    private String fromIdentity;
    private String toIdentity;
    /** Masked; never the raw secret. */
    private String sharedSecretMasked;
    private boolean sharedSecretSet;
    private String deliveryMode;
    private boolean enabled;
    private LocalDateTime lastTestAt;
    private String lastTestStatus;
    private String lastTestMessage;
    private LocalDateTime updatedAt;
}
