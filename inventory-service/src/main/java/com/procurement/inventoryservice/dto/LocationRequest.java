package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LocationRequest {

    @NotBlank(message = "Location code is required")
    private String code;

    @NotBlank(message = "Location name is required")
    private String name;

    /** WAREHOUSE | ZONE | BIN | STORE | VIRTUAL */
    private String type;

    private Long parentLocationId;

    private Integer pickSequence;
    private String aisle;
    private String bay;

    private String address;

    private String timezone;

    private Boolean active;
}
