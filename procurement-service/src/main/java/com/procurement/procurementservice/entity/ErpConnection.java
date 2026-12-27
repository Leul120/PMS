package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "erp_connections", indexes = {
    @Index(name = "idx_erp_conn_tenant", columnList = "tenantId", unique = true)
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErpConnection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 120)
    private String name = "Default ERP";

    /** Target endpoint for PO export (POST). Optional when deliveryMode=STUB. */
    @Column(length = 512)
    private String baseUrl;

    /** NONE | API_KEY | BASIC */
    @Column(nullable = false, length = 20)
    private String authType = "NONE";

    /** Opaque credential (API key or basic password). Never return raw on GET — mask in DTO. */
    @Column(length = 512)
    private String apiKey;

    private String username;

    /** JSON | CSV */
    @Column(nullable = false, length = 16)
    private String format = "JSON";

    /** STUB = log + mark SENT; HTTP = POST to baseUrl */
    @Column(nullable = false, length = 16)
    private String deliveryMode = "STUB";

    @Column(nullable = false)
    private boolean enabled = false;

    @Column(nullable = false)
    private boolean autoExportOnApprove = true;

    private LocalDateTime lastTestAt;

    /** OK | FAILED | null */
    @Column(length = 20)
    private String lastTestStatus;

    @Column(length = 500)
    private String lastTestMessage;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();
}
