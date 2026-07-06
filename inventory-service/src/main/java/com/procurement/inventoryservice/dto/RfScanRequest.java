package com.procurement.inventoryservice.dto;

import lombok.Data;

@Data
public class RfScanRequest {
    /** Optional location barcode / code. */
    private String locationCode;
    /** Item barcode or SKU. */
    private String itemCode;
    private String barcode;
    private Integer quantity;
    private String lotNumber;
    private String serial;
    private Long taskId;
    private Long packId;
    private Long waveId;
}
