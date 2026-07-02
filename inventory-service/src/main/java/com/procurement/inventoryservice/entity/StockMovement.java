package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "stock_movements", indexes = {
    @Index(name = "idx_movements_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_movements_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_movements_tenant_created", columnList = "tenantId, createdAt"),
    @Index(name = "idx_movements_reference", columnList = "referenceType, referenceId"),
    @Index(name = "idx_movements_location_id", columnList = "locationId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    private Long locationId;

    /** RECEIPT | ISSUE | ADJUSTMENT | RESERVE | RELEASE | TRANSFER_IN | TRANSFER_OUT | CYCLE_COUNT */
    @Column(nullable = false)
    private String movementType;

    @Column(nullable = false)
    private Integer quantityDelta;

    private Integer quantityBefore;

    private Integer quantityAfter;

    private Integer reservedBefore;

    private Integer reservedAfter;

    /** PO | DELIVERY | REQUISITION | MANUAL | CYCLE_COUNT | TRANSFER */
    private String referenceType;

    private Long referenceId;

    private String reasonCode;

    private String notes;

    private Long performedBy;

    private String lotNumber;

    private String serialNumber;

    /** Unit cost applied to this movement (receipt cost or COGS on issue). */
    @Column(precision = 19, scale = 6)
    private BigDecimal unitCost;

    /** Absolute extended cost for the movement quantity. */
    @Column(precision = 19, scale = 6)
    private BigDecimal totalCost;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
