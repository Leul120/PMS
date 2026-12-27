package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "contracts", indexes = {
    @Index(name = "idx_contract_tenant", columnList = "tenantId"),
    @Index(name = "idx_contract_tenant_status", columnList = "tenantId, status"),
    @Index(name = "idx_contract_vendor", columnList = "vendorId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Contract {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 40)
    private String contractNumber;

    @Column(nullable = false)
    private Long vendorId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    private LocalDate startDate;

    private LocalDate endDate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalValue = BigDecimal.ZERO;

    /** Remaining commit capacity for release POs. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal remainingValue = BigDecimal.ZERO;

    @Column(length = 8)
    private String currency = "USD";

    private String costCenter;

    private String glAccount;

    /** Optional RFQ that sourced this contract. */
    private Long sourceRfqId;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /** Business amendment counter (not Hibernate @Version). */
    @Column(nullable = false)
    private Integer amendmentVersion = 1;

    /** Cumulative savings realized on release POs. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal realizedSavings = BigDecimal.ZERO;

    private Long createdBy;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    @Version
    private Long version;
}
