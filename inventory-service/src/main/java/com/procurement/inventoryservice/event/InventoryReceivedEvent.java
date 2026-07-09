package com.procurement.inventoryservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Published to {@code inventory.received} after a completed delivery has been
 * receipted into inventory.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryReceivedEvent {
    private Long tenantId;
    private Long deliveryId;
    private Long poId;
    private List<InventoryReceivedLineEvent> lines;
}
