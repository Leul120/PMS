package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PackLineConfirmRequest {
    /** Confirm by pack line id (preferred). */
    private Long lineId;

    /** Or confirm by scanning item code / barcode matching a line. */
    private String itemCode;

    /** Optional scanned barcode (resolved to itemCode by caller if needed). */
    private String barcode;

    /** Optional quantity confirmation; defaults to full line qty when omitted. */
    private Integer quantity;
}
