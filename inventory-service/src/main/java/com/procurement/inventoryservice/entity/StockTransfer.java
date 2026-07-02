package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_transfers", indexes = {
    @Index(name = "idx_transfers_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_transfers_tenant_number", columnList = "tenantId, transferNumber"),
    @Index(name = "idx_transfers_status", columnList = "status"),
    @Index(name = "idx_transfers_from_location", columnList = "fromLocationId"),
    @Index(name = "idx_transfers_to_location", columnList = "toLocationId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockTransfer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String transferNumber;

    @Column(nullable = false)
    private Long fromLocationId;

    @Column(nullable = false)
    private Long toLocationId;

    /** DRAFT | IN_TRANSIT | COMPLETED | CANCELLED */
    @Column(nullable = false)
    private String status;

    private String notes;

    private Long createdBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime shippedAt;

    private LocalDateTime completedAt;
}
