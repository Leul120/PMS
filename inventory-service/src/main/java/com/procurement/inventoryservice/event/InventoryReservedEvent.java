package com.procurement.inventoryservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Published to {@code inventory.reserved} after inventory has been reserved
 * against an approved purchase order.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryReservedEvent {
    private Long tenantId;
    private Long poId;
    private List<InventoryReservedLineEvent> lines;
}
