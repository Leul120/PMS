package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class IssueStockRequest {

    @NotBlank(message = "Item code is required")
    private String itemCode;

    @NotNull(message = "Quantity is required")
    private Integer quantity;

    /** Alternate UOM — converted to base UOM before stock update. */
    private String uom;

    private Long locationId;

    private String lotNumber;

    private List<String> serialNumbers;

    private String reasonCode;

    private String notes;

    /** When true, issue BOM components only (virtual kit). Default false = issue finished kit stock. */
    private Boolean explodeKit;

    /** PO | DELIVERY | REQUISITION | MANUAL | CYCLE_COUNT | TRANSFER */
    private String referenceType;

    private Long referenceId;
}
