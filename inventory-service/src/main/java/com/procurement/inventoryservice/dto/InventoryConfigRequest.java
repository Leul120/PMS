package com.procurement.inventoryservice.dto;

import lombok.Data;

@Data
public class InventoryConfigRequest {

    /** RETAIL | MANUFACTURING | HEALTHCARE | CONSTRUCTION | SERVICES | GENERAL */
    private String profileCode;

    /** List of enabled module keys — serialized to JSON internally. */
    private java.util.List<String> enabledModules;

    private Long defaultLocationId;

    private Boolean allowNegativeStock;

    private Boolean autoReserveOnPoApproval;

    /** Track PO as inbound on-order supply (recommended). Default true for new tenants. */
    private Boolean trackPurchaseSupplyOnPoApproval;

    private Boolean autoReceiveOnDelivery;

    /** MIN_MAX | REORDER_POINT */
    private String lowStockStrategy;

    /** FIFO | AVERAGE */
    private String valuationMethod;

    /**
     * Free-form UI preferences (table columns, layout). Keys are client-defined.
     * Example: { "tables": { "catalog": { "visible": [...], "order": [...] } } }
     */
    private java.util.Map<String, Object> uiPreferences;
}
