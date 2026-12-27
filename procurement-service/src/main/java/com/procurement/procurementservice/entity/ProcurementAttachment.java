package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "procurement_attachments", indexes = {
    @Index(name = "idx_attach_tenant", columnList = "tenantId"),
    @Index(name = "idx_attach_entity", columnList = "tenantId, entityType, entityId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcurementAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** REQUISITION | PURCHASE_ORDER | CHANGE_ORDER */
    @Column(nullable = false, length = 40)
    private String entityType;

    @Column(nullable = false)
    private Long entityId;

    private String documentName;

    /** Tenant-defined category used by workflow transition requirements. */
    @Column(length = 80)
    private String documentCategory;

    private String originalFilename;

    private String contentType;

    @Column(columnDefinition = "BYTEA")
    private byte[] fileContent;

    private Long uploadedBy;

    private LocalDateTime uploadedAt = LocalDateTime.now();
}
