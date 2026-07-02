package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "stock_returns", indexes = {
    @Index(name = "idx_returns_tenant", columnList = "tenantId"),
    @Index(name = "idx_returns_status", columnList = "status"),
    @Index(name = "idx_returns_number", columnList = "tenantId, returnNumber")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockReturn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String returnNumber;

    /** DRAFT | RECEIVED | CANCELLED */
    @Column(nullable = false)
    private String status;

    private Long locationId;

    /** Optional link to original delivery / PO */
    private String referenceType;
    private Long referenceId;

    private String reasonCode;
    private String notes;
    private Long createdBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime receivedAt;
}
