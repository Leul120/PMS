package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "workflow_transitions", indexes = {
    @Index(name = "idx_workflow_transition_from", columnList = "workflowId, fromState")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class WorkflowTransition {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long workflowId;
    @Column(nullable = false, length = 80) private String fromState;
    @Column(nullable = false, length = 80) private String toState;
    @Column(nullable = false, length = 120) private String label;
    /** Tenant-selected capability to invoke after validation, e.g. ISSUE_LETTER or REQUEST_DELIVERY. */
    @Column(length = 80) private String actionKey;
    /** Tenant-managed official-document template/stamp keys selected for this action. */
    @Column(length = 80) private String templateKey;
    @Column(length = 80) private String stampKey;
    @Column(length = 64) private String actionRole;
    /** Comma-separated tenant role identifiers to notify after this transition. */
    @Column(length = 500) private String notifyRoles;
    @Column(columnDefinition = "TEXT") private String instructions;
    @Column(columnDefinition = "TEXT") private String signatureRules;
}
