package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_items", indexes = {
    @Index(name = "idx_inventory_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_inventory_tenant_code", columnList = "tenantId, itemCode"),
    @Index(name = "idx_inventory_item_code", columnList = "itemCode"),
    @Index(name = "idx_inventory_category", columnList = "category"),
    @Index(name = "idx_inventory_quantity", columnList = "quantity"),
    @Index(name = "idx_inventory_location_id", columnList = "locationId"),
    @Index(name = "idx_inventory_tenant_barcode", columnList = "tenantId, barcode")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_inventory_tenant_itemcode", columnNames = {"tenantId", "itemCode"})
})
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = Long.class))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InventoryItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    @NotBlank(message = "Item code is required")
    private String itemCode;

    /** Optional scannable barcode (unique per tenant when set — enforced in service). */
    @Column
    private String barcode;

    @Column(nullable = false)
    @NotBlank(message = "Name is required")
    private String name;

    private String description;

    @Column(nullable = false)
    @NotNull(message = "Quantity is required")
    @Min(value = 0, message = "Quantity cannot be negative")
    private Integer quantity;

    @Column(nullable = false)
    @NotNull(message = "Minimum stock level is required")
    @Min(value = 0, message = "Min stock cannot be negative")
    private Integer minStock;

    @Column(nullable = false)
    @NotNull(message = "Maximum stock level is required")
    @Min(value = 1, message = "Max stock must be at least 1")
    private Integer maxStock;

    /** Trigger level when lowStockStrategy=REORDER_POINT (falls back to minStock if null). */
    private Integer reorderPoint;

    /** Suggested order quantity when below reorder point. */
    private Integer reorderQuantity;

    /** Extra buffer above reorder point for netting. */
    private Integer safetyStock;

    /** Supplier lead time in days (informational / planning). */
    private Integer leadTimeDays;

    private String unit;
    private String location;
    private String category;

    private Long locationId;

    /** Quantity currently reserved (e.g. against approved POs or transfers); defaults to 0. */
    private Integer reservedQuantity = 0;

    /** STOCK | SERVICE | KIT | ASSET */
    private String itemType;

    /** NONE | LOT | SERIAL | BATCH */
    private String trackingMode;

    @Column(columnDefinition = "TEXT")
    private String attributesJson;

    private String baseUom;

    /** Running average unit cost (used when valuationMethod=AVERAGE). */
    @Column(precision = 19, scale = 6)
    private BigDecimal averageUnitCost;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Open purchase-supply remaining (set by service layer for API responses). */
    @Transient
    private Integer onOrderQuantity;

    /** available + onOrder (set by service layer). */
    @Transient
    private Integer projectedAvailable;

    /** Quantity on hand minus whatever is currently reserved. */
    public Integer getAvailable() {
        return quantity - (reservedQuantity == null ? 0 : reservedQuantity);
    }

    public int effectiveSafetyStock() {
        return safetyStock != null && safetyStock > 0 ? safetyStock : 0;
    }

    public String getStatus() {
        int available = getAvailable();
        if (available <= 0) return "critical";
        int threshold = reorderPoint != null ? reorderPoint : minStock;
        if (available <= threshold) return "low";
        return "normal";
    }

    public int effectiveReorderPoint() {
        return reorderPoint != null ? reorderPoint : (minStock != null ? minStock : 0);
    }

    public int effectiveReorderQuantity() {
        if (reorderQuantity != null && reorderQuantity > 0) return reorderQuantity;
        int max = maxStock != null ? maxStock : 0;
        int avail = getAvailable();
        return Math.max(1, max - avail);
    }
}
