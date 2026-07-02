package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "replenishment_suggestions", indexes = {
    @Index(name = "idx_replenish_tenant_status", columnList = "tenantId, status"),
    @Index(name = "idx_replenish_tenant_item", columnList = "tenantId, itemId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class ReplenishmentSuggestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private String itemCode;

    private String itemName;

    @Column(nullable = false)
    private Integer suggestedQty;

    private Integer available;
    private Integer onOrder;
    private Integer projectedAvailable;
    private Integer reorderPoint;
    private Integer safetyStock;

    private String reason;

    /** OPEN | APPROVED | DISMISSED | ORDERED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    private Long approvedBy;
    private LocalDateTime approvedAt;

    /** Linked purchase requisition when status is ORDERED. */
    private Long requisitionId;

    /** Linked PO when requisition converts to an approved PO. */
    private Long poId;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
