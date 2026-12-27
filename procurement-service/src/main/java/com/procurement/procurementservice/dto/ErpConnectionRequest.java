package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ErpConnectionRequest {
    @NotBlank
    @Size(max = 120)
    private String name;

    @Size(max = 512)
    private String baseUrl;

    /** NONE | API_KEY | BASIC */
    private String authType = "NONE";

    /** Set to update; omit/blank to leave existing key unchanged. */
    private String apiKey;

    private String username;

    /** JSON | CSV */
    private String format = "JSON";

    /** STUB | HTTP */
    private String deliveryMode = "STUB";

    private boolean enabled;

    private boolean autoExportOnApprove = true;
}
