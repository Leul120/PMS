package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "punchout_supplier_connections", indexes = {
    @Index(name = "idx_punchout_conn_tenant", columnList = "tenantId", unique = true)
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutSupplierConnection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 120)
    private String name = "Supplier punchout";

    /** Supplier PunchOutSetupRequest POST URL. Optional when deliveryMode=STUB. */
    @Column(length = 512)
    private String supplierPunchoutUrl;

    /** cXML From Credential identity (buyer network id). */
    @Column(length = 120)
    private String fromIdentity = "ProcureProBuyer";

    /** cXML To Credential identity (supplier network id). */
    @Column(length = 120)
    private String toIdentity = "SupplierNetwork";

    /** Shared secret for Header Sender / inbound validation. Masked on GET. */
    @Column(length = 256)
    private String sharedSecret;

    /**
     * STUB = local simulate page (no real supplier HTTP).
     * HTTP = browser Form POST of PunchOutSetupRequest to supplierPunchoutUrl.
     */
    @Column(nullable = false, length = 16)
    private String deliveryMode = "STUB";

    @Column(nullable = false)
    private boolean enabled = false;

    private LocalDateTime lastTestAt;

    @Column(length = 20)
    private String lastTestStatus;

    @Column(length = 500)
    private String lastTestMessage;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();
}
