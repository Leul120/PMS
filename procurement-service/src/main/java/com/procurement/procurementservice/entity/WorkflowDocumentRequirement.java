package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "workflow_document_requirements", indexes = {
    @Index(name = "idx_workflow_document_transition", columnList = "transitionId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class WorkflowDocumentRequirement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long transitionId;
    /** Tenant-defined attachment category, e.g. AWARD_LETTER or INSPECTION_REPORT. */
    @Column(nullable = false, length = 80) private String documentCategory;
    /** Optional identifier for a tenant-managed editable letter template. */
    @Column(length = 120) private String templateKey;
}
