package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "erp_export_jobs", indexes = {
    @Index(name = "idx_erp_job_tenant", columnList = "tenantId"),
    @Index(name = "idx_erp_job_po", columnList = "tenantId, poId"),
    @Index(name = "idx_erp_job_status", columnList = "tenantId, status"),
    @Index(name = "idx_erp_job_idem", columnList = "idempotencyKey", unique = true)
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErpExportJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long poId;

    private Long connectionId;

    /** PENDING | SENT | FAILED | SKIPPED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    private Integer responseCode;

    @Column(columnDefinition = "TEXT")
    private String responseBody;

    @Column(nullable = false)
    private int attemptCount = 0;

    @Column(length = 500)
    private String lastError;

    @Column(nullable = false, length = 120)
    private String idempotencyKey;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    private LocalDateTime sentAt;
}
