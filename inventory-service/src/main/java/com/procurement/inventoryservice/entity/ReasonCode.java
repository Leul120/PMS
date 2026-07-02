package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "reason_codes", indexes = {
    @Index(name = "idx_reason_codes_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_reason_codes_tenant_code", columnList = "tenantId, code")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_reason_codes_tenant_code", columnNames = {"tenantId", "code"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class ReasonCode {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String code;

    private String label;

    /** Comma-separated list of applicable MovementType values. */
    @Column(columnDefinition = "TEXT")
    private String movementTypes;

    @Column(nullable = false)
    private boolean requiresApproval = false;

    @Column(nullable = false)
    private boolean active = true;
}
