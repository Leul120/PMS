package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "idempotency_records", indexes = {
    @Index(name = "idx_idem_tenant", columnList = "tenantId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_idem_tenant_key_route", columnNames = {"tenantId", "idempotencyKey", "routeHash"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class IdempotencyRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 128)
    private String idempotencyKey;

    /** Normalized METHOD + path without query (e.g. POST:/api/purchase-orders). */
    @Column(nullable = false, length = 200)
    private String routeHash;

    @Column(nullable = false)
    private Integer statusCode = 200;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String responseBody;

    @Column(length = 120)
    private String contentType = "application/json";

    @CreationTimestamp
    private LocalDateTime createdAt;
}
