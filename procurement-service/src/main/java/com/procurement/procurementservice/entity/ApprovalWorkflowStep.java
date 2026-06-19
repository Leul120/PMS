package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "approval_workflow_steps", indexes = {
    @Index(name = "idx_awf_step_workflow", columnList = "workflowId, stepOrder")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class ApprovalWorkflowStep {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long workflowId;

    /** 1-based sequence for multi-step flows (requisitions). */
    @Column(nullable = false)
    private Integer stepOrder;

    /** Role that may approve this step (MANAGER, DIRECTOR, ADMIN, …). */
    @Column(nullable = false, length = 64)
    private String approverRole;

    /** Step applies when document amount >= this threshold. */
    @Column(nullable = false)
    private BigDecimal triggerMinAmount = BigDecimal.ZERO;

    private String label;

    /** Null = any department. */
    private String matchDepartment;

    /** Null = any category. */
    private String matchCategory;

    /** Null = any cost center. */
    private String matchCostCenter;
}
