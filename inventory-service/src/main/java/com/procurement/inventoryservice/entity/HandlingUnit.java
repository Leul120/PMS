package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "handling_units", indexes = {
    @Index(name = "idx_hu_tenant_code", columnList = "tenantId, huCode"),
    @Index(name = "idx_hu_pack", columnList = "packOrderId"),
    @Index(name = "idx_hu_status", columnList = "tenantId, status")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_hu_tenant_code", columnNames = {"tenantId", "huCode"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class HandlingUnit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 64)
    private String huCode;

    /** TOTE | CARTON | PALLET | LPN */
    @Column(nullable = false, length = 20)
    private String type = "CARTON";

    /** OPEN | IN_USE | PACKED | SHIPPED | CLOSED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    private Long locationId;
    private Long packOrderId;
    private Long parentHuId;

    /** Optional carrier / tracking label. */
    private String carrierCode;
    private String trackingNumber;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime closedAt;
}
