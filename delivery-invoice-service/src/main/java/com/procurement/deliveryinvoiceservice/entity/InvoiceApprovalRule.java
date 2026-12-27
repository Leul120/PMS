package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_approval_rule", indexes = {
    @Index(name = "idx_invoice_approval_rule_tenant", columnList = "tenantId, active, priority")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceApprovalRule {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long ruleId;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private String name;
    private BigDecimal minimumAmount;
    private BigDecimal maximumAmount;
    private String department;
    private String costCenter;
    private String category;
    private String vendorRisk;
    private Long approverUserId;
    private String approverRole;
    @Column(nullable = false) private Integer priority = 100;
    @Column(nullable = false) private Boolean active = true;
}
