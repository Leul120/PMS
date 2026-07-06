package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * DTO for creating/updating inventory items.
 * Prevents mass-assignment of internal fields (id, createdAt, updatedAt).
 */
@Data
public class InventoryItemRequest {

    @NotBlank(message = "Item code is required")
    private String itemCode;

    /** Optional unique barcode for warehouse scan. */
    private String barcode;

    @NotBlank(message = "Name is required")
    private String name;

    private String description;

    /** Required on create; ignored on update (qty changes via adjust/movements). */
    @Min(value = 0, message = "Quantity cannot be negative")
    private Integer quantity;

    @NotNull(message = "Minimum stock level is required")
    @Min(value = 0, message = "Min stock cannot be negative")
    private Integer minStock;

    @NotNull(message = "Maximum stock level is required")
    @Min(value = 1, message = "Max stock must be at least 1")
    private Integer maxStock;

    private Integer reorderPoint;
    private Integer reorderQuantity;

    private String unit;
    private String location;
    private String category;

    private Long locationId;

    /** STOCK | SERVICE | KIT | ASSET */
    private String itemType;

    /** NONE | LOT | SERIAL | BATCH */
    private String trackingMode;

    private String attributesJson;

    private String baseUom;
}
