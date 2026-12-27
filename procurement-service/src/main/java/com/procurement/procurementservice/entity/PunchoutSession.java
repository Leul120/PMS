package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "punchout_sessions", indexes = {
    @Index(name = "idx_punchout_tenant", columnList = "tenantId"),
    @Index(name = "idx_punchout_token", columnList = "sessionToken", unique = true),
    @Index(name = "idx_punchout_status", columnList = "tenantId, status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long buyerUserId;

    @Column(nullable = false, length = 64, unique = true)
    private String sessionToken;

    /** OPEN | SUBMITTED | EXPIRED | CANCELLED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @Column(length = 512)
    private String returnUrl;

    @Column(length = 120)
    private String department = "Punchout";

    private String costCenter;

    private String glAccount;

    @Column(length = 8)
    private String currency = "USD";

    /** cXML BuyerCookie echo */
    @Column(length = 120)
    private String buyerCookie;

    /** HOSTED | EXTERNAL */
    @Column(nullable = false, length = 20)
    private String mode = "HOSTED";

    private Long connectionId;

    /** Generated PunchOutSetupRequest cXML for EXTERNAL mode. */
    @Column(columnDefinition = "TEXT")
    private String setupCxml;

    private Long draftRequisitionId;

    private LocalDateTime expiresAt;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime submittedAt;
}
