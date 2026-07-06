package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ManualReceiptRequest {

    @NotBlank(message = "Item code is required")
    private String itemCode;

    @NotNull(message = "Quantity is required")
    private Integer quantity;

    /** Alternate UOM — converted to base UOM before stock update. */
    private String uom;

    private Long locationId;

    private String lotNumber;

    private List<String> serialNumbers;

    private java.time.LocalDate expiryDate;

    private String reasonCode;

    private String notes;

    /** Unit cost for valuation (receipt). */
    private BigDecimal unitCost;

    /** PO | DELIVERY | REQUISITION | MANUAL | CYCLE_COUNT | TRANSFER */
    private String referenceType;

    private Long referenceId;
}
