package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "match_tolerance_settings", uniqueConstraints = {
    @UniqueConstraint(name = "uk_match_tol_tenant", columnNames = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class MatchToleranceSettings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** Allowed % variance on quantity (0 = exact). */
    @Column(precision = 8, scale = 4)
    private BigDecimal quantityTolerancePercent = BigDecimal.ZERO;

    /** Allowed % variance on price/amount (0 = exact). */
    @Column(precision = 8, scale = 4)
    private BigDecimal priceTolerancePercent = BigDecimal.ZERO;

    @Column(precision = 8, scale = 4)
    private BigDecimal amountTolerancePercent = BigDecimal.ZERO;

    private LocalDateTime updatedAt = LocalDateTime.now();
}
