package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "procurement_policy_rules", indexes = {
    @Index(name = "idx_policy_tenant", columnList = "tenantId"),
    @Index(name = "idx_policy_tenant_active", columnList = "tenantId, active")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcurementPolicyRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 120)
    private String name;

    /** AMOUNT_LIMIT | CATEGORY_BLOCK | VENDOR_REQUIRED | MAVERICK_THRESHOLD */
    @Column(nullable = false, length = 40)
    private String ruleType;

    /** BLOCK | WARN | HOLD */
    @Column(nullable = false, length = 20)
    private String action = "WARN";

    private boolean active = true;

    private Integer priority = 100;

    private BigDecimal matchAmountMin;

    private BigDecimal matchAmountMax;

    private String matchCategory;

    private String matchDepartment;

    private String matchCostCenter;

    /** For VENDOR_REQUIRED / MAVERICK: require awarded contract or catalog path. */
    private Boolean requireContract;

    private String message;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();
}
