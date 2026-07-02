package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "tenant_inventory_config", indexes = {
    @Index(name = "idx_tenant_inventory_config_tenant_id", columnList = "tenantId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_tenant_inventory_config_tenant", columnNames = {"tenantId"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class TenantInventoryConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** RETAIL | MANUFACTURING | HEALTHCARE | CONSTRUCTION | SERVICES | GENERAL */
    @Column(nullable = false)
    private String profileCode;

    /** JSON array string of enabled module keys. */
    @Column(columnDefinition = "TEXT")
    private String enabledModules;

    private Long defaultLocationId;

    @Column(nullable = false)
    private boolean allowNegativeStock = false;

    @Column(nullable = false)
    private boolean autoReserveOnPoApproval = false;

    /**
     * When true, po.approved creates expected inbound purchase-supply (on-order),
     * not an on-hand reservation.
     */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean trackPurchaseSupplyOnPoApproval = true;

    @Column(nullable = false)
    private boolean autoReceiveOnDelivery = false;

    /** MIN_MAX | REORDER_POINT */
    private String lowStockStrategy;

    /** FIFO | AVERAGE */
    private String valuationMethod;

    /**
     * JSON map of UI preferences, e.g. table column visibility/order:
     * {"tables":{"catalog":{"visible":["name","sku",...],"order":[...]}}}
     */
    @Column(columnDefinition = "TEXT")
    private String uiPreferencesJson;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
