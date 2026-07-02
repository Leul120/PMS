package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_positions", indexes = {
    @Index(name = "idx_stock_pos_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_stock_pos_tenant_location", columnList = "tenantId, locationId"),
    @Index(name = "idx_stock_pos_item_code", columnList = "tenantId, itemCode")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_stock_pos_tenant_item_location",
        columnNames = {"tenantId", "itemId", "locationId"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockPosition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    @Column(nullable = false)
    private Long locationId;

    @Column(nullable = false)
    private Integer onHand = 0;

    @Column(nullable = false)
    private Integer reserved = 0;

    /** Optimistic lock; must never be null — Hibernate NPE on increment if null. */
    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public int getAvailable() {
        return (onHand != null ? onHand : 0) - (reserved != null ? reserved : 0);
    }
}
