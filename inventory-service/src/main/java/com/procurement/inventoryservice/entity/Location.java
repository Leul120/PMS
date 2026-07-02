package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_locations", indexes = {
    @Index(name = "idx_locations_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_locations_tenant_code", columnList = "tenantId, code"),
    @Index(name = "idx_locations_parent", columnList = "parentLocationId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_locations_tenant_code", columnNames = {"tenantId", "code"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class Location {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    @NotBlank(message = "Location code is required")
    private String code;

    @Column(nullable = false)
    @NotBlank(message = "Location name is required")
    private String name;

    /** WAREHOUSE | ZONE | BIN | STORE | VIRTUAL */
    @Column(nullable = false)
    private String type;

    private Long parentLocationId;

    /** Directed pick path ordering (lower first). */
    private Integer pickSequence;

    private String aisle;

    private String bay;

    private String address;

    private String timezone;

    @Column(nullable = false)
    private boolean active = true;

    @Column(columnDefinition = "TEXT")
    private String attributesJson;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
