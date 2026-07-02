package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "pending_adjustments", indexes = {
    @Index(name = "idx_padj_tenant", columnList = "tenantId"),
    @Index(name = "idx_padj_status", columnList = "tenantId, status"),
    @Index(name = "idx_padj_item", columnList = "inventoryItemId"),
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PendingAdjustment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long inventoryItemId;

    private String itemCode;
    private String itemName;

    @Column(nullable = false)
    private Integer quantityChange;

    private String reasonCode;

    @Column(length = 1000)
    private String notes;

    private Long locationId;

    /** PENDING, APPROVED, REJECTED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    /** SEQUENTIAL | TIER — snapshot from workflow at creation. */
    @Column(length = 20)
    private String approvalMode = "TIER";

    /** Current step in a SEQUENTIAL chain (1-based). */
    private Integer currentApprovalLevel = 1;

    /** Max level required for this amount when SEQUENTIAL. */
    private Integer requiredMaxLevel = 1;

    /** Role required for the current approval step. */
    private String requiredApproverRole;

    private Long requestedByUserId;
    private String requestedByRole;

    private Long approvedByUserId;
    private String approvedByRole;
    private String rejectionReason;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime resolvedAt;
}
