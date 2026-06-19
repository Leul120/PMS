package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "approval_delegations", indexes = {
    @Index(name = "idx_delegation_tenant", columnList = "tenantId"),
    @Index(name = "idx_delegation_delegate", columnList = "tenantId, delegateUserId, active")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalDelegation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** User who owns the approval authority. */
    @Column(nullable = false)
    private Long delegatorUserId;

    /** User allowed to act in place of the delegator. */
    @Column(nullable = false)
    private Long delegateUserId;

    /** Role the delegate may exercise (must match a workflow step role). */
    @Column(nullable = false, length = 80)
    private String delegatedRole;

    /** Null = all entity types. */
    private String entityType;

    private LocalDateTime startsAt;

    private LocalDateTime endsAt;

    @Column(nullable = false)
    private boolean active = true;

    private String notes;

    private LocalDateTime createdAt = LocalDateTime.now();
}
