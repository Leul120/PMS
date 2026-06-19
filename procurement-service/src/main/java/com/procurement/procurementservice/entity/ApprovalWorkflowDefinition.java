package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "approval_workflow_definitions", indexes = {
    @Index(name = "idx_awf_tenant_type", columnList = "tenantId, entityType, active")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_awf_tenant_type_name", columnNames = {"tenantId", "entityType", "name"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class ApprovalWorkflowDefinition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** REQUISITION | PURCHASE_ORDER | INVENTORY_ADJUSTMENT */
    @Column(nullable = false, length = 64)
    private String entityType;

    @Column(nullable = false, length = 120)
    private String name;

    private boolean active = true;

    /** Amounts below this auto-approve (no workflow). */
    private BigDecimal autoApproveBelowAmount;

    /**
     * SEQUENTIAL = multi-level chain (each step must approve in order).
     * TIER = single approval by the highest matching amount step.
     */
    @Column(nullable = false, length = 20)
    private String approvalMode = "TIER";

    /** Hours after pending before a reminder is emitted (null = off). */
    private Integer remindAfterHours;

    /** Hours after pending before escalation is emitted (null = off). */
    private Integer escalateAfterHours;

    /** Role notified on escalation (optional). */
    @Column(length = 64)
    private String escalateToRole;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
