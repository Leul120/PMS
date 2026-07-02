package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "lot_batches", indexes = {
    @Index(name = "idx_lot_batches_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_lot_batches_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_lot_batches_location_id", columnList = "locationId"),
    @Index(name = "idx_lot_batches_status", columnList = "status")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_lot_batches_tenant_item_lot_location",
        columnNames = {"tenantId", "itemId", "lotNumber", "locationId"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class LotBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    private Long locationId;

    @Column(nullable = false)
    private String lotNumber;

    @Column(nullable = false)
    private Integer quantity;

    private LocalDate expiryDate;

    private LocalDate receivedDate;

    private Long supplierId;

    /** ACTIVE | QUARANTINE | EXPIRED | DEPLETED */
    @Column(nullable = false)
    private String status;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
