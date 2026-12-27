package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_control_policy",
    uniqueConstraints = @UniqueConstraint(name = "uk_invoice_control_policy_tenant", columnNames = "tenantId"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceControlPolicy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long policyId;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private BigDecimal unusuallyHighAmount = new BigDecimal("100000");
    @Column(nullable = false) private Integer similarInvoiceWindowDays = 90;
    @Column(nullable = false) private Integer splitInvoiceWindowDays = 14;
    @Column(nullable = false) private Boolean requireSeparateSubmitterApprover = true;
    @Column(nullable = false) private Boolean enforceOpenAccountingPeriod = false;
    private String defaultApproverRole;
    private String highValueApproverRole;
    private LocalDateTime updatedAt;
    private Long updatedBy;
}
