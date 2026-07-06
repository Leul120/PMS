package com.procurement.inventoryservice.dto;

import lombok.Data;

@Data
public class PackShipRequest {
    private String carrierCode;
    private String trackingNumber;
    private Long handlingUnitId;
    /** Staging / ship-from location; defaults to item location when omitted. */
    private Long fromLocationId;
}
