package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Expected inbound supply from an approved purchase order (not an on-hand reservation).
 */
@Entity
@Table(name = "purchase_supplies", indexes = {
    @Index(name = "idx_purchase_supply_tenant", columnList = "tenantId"),
    @Index(name = "idx_purchase_supply_po", columnList = "tenantId, poId"),
    @Index(name = "idx_purchase_supply_status", columnList = "tenantId, status")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_purchase_supply_tenant_po", columnNames = {"tenantId", "poId"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PurchaseSupply {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long poId;

    private Long vendorId;

    /** OPEN | PARTIAL | CLOSED | CANCELLED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    private LocalDate expectedDate;

    @OneToMany(mappedBy = "supply", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PurchaseSupplyLine> lines = new ArrayList<>();

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
