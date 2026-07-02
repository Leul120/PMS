package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "serial_numbers", indexes = {
    @Index(name = "idx_serial_numbers_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_serial_numbers_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_serial_numbers_location_id", columnList = "locationId"),
    @Index(name = "idx_serial_numbers_status", columnList = "status")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_serial_numbers_tenant_serial", columnNames = {"tenantId", "serial"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class SerialNumber {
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
    private String serial;

    /** IN_STOCK | ISSUED | RETURNED | QUARANTINE */
    @Column(nullable = false)
    private String status;

    private String referenceType;

    private Long referenceId;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
