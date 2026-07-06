package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class HandlingUnitRequest {
    @NotBlank
    private String huCode;

    /** TOTE | CARTON | PALLET | LPN */
    private String type;

    private Long locationId;
    private Long packOrderId;
    private Long parentHuId;
    private String carrierCode;
    private String trackingNumber;
}
