package com.procurement.inventoryservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Published to {@code inventory.low-stock} whenever an item's available quantity
 * drops to or below its minimum stock level.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryLowStockEvent {
    private Long tenantId;
    private Long itemId;
    private String itemCode;
    private String name;
    private Integer quantity;
    private Integer available;
    private Integer reserved;
    private Integer minStock;
    private String status;
    private Long locationId;
}
