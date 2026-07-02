package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_reservations", indexes = {
    @Index(name = "idx_reservations_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_reservations_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_reservations_reference", columnList = "referenceType, referenceId"),
    @Index(name = "idx_reservations_status", columnList = "status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockReservation {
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
    private Integer quantity;

    private String referenceType;

    private Long referenceId;

    /** ACTIVE | RELEASED | FULFILLED | CANCELLED */
    @Column(nullable = false)
    private String status;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
