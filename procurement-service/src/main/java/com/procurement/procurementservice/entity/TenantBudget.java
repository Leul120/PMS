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
@Table(name = "tenant_budgets", indexes = {
    @Index(name = "idx_budget_tenant", columnList = "tenantId"),
    @Index(name = "idx_budget_tenant_period", columnList = "tenantId, periodStart, periodEnd")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TenantBudget {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** Null = applies to any department. */
    private String department;

    /** Null = applies to any cost center. */
    private String costCenter;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    /** Soft-reserved on PR submit / firm-committed on approve. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal reservedAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal committedAmount = BigDecimal.ZERO;

    @Column(length = 8)
    private String currency = "USD";

    @Column(nullable = false)
    private boolean active = true;

    private String name;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    @Version
    private Long version;

    public BigDecimal available() {
        return amount.subtract(reservedAmount).subtract(committedAmount);
    }
}
