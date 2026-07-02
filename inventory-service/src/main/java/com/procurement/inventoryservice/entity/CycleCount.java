package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "cycle_counts", indexes = {
    @Index(name = "idx_cycle_counts_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_cycle_counts_location_id", columnList = "locationId"),
    @Index(name = "idx_cycle_counts_status", columnList = "status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class CycleCount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long locationId;

    /** OPEN | SUBMITTED | POSTED | CANCELLED */
    @Column(nullable = false)
    private String status;

    private Long countedBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime submittedAt;

    private LocalDateTime postedAt;
}
