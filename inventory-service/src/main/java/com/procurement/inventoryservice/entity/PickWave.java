package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "pick_waves", indexes = {
    @Index(name = "idx_waves_tenant", columnList = "tenantId"),
    @Index(name = "idx_waves_status", columnList = "status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PickWave {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String waveNumber;

    /** OPEN | PICKING | COMPLETED | CANCELLED */
    @Column(nullable = false)
    private String status;

    private Long fromLocationId;
    private String notes;
    private Long createdBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime completedAt;
}
