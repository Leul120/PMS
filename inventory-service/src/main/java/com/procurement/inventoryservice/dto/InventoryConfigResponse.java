package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryConfigResponse {
    private Long id;
    private Long tenantId;
    private String profileCode;
    private List<String> enabledModules;
    private Long defaultLocationId;
    private boolean allowNegativeStock;
    private boolean autoReserveOnPoApproval;
    private boolean trackPurchaseSupplyOnPoApproval;
    private boolean autoReceiveOnDelivery;
    private String lowStockStrategy;
    private String valuationMethod;
    private java.util.Map<String, Object> uiPreferences;
}
