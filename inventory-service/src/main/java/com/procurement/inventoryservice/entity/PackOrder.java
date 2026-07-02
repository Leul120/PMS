package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "pack_orders", indexes = {
    @Index(name = "idx_packs_tenant", columnList = "tenantId"),
    @Index(name = "idx_packs_status", columnList = "status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PackOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String packNumber;

    /** OPEN | PACKED | SHIPPED | CANCELLED */
    @Column(nullable = false)
    private String status;

    private Long waveId;
    private String notes;
    private Long createdBy;

    private String carrierCode;
    private String trackingNumber;
    private Long handlingUnitId;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime packedAt;
    private LocalDateTime shippedAt;
}
