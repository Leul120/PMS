package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_approval_delegation", indexes = {
    @Index(name = "idx_invoice_delegation_active", columnList = "tenantId, delegatorId, delegateId, active")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceApprovalDelegation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long delegationId;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long delegatorId;
    @Column(nullable = false) private Long delegateId;
    @Column(nullable = false) private LocalDate startDate;
    @Column(nullable = false) private LocalDate endDate;
    @Column(nullable = false) private Boolean active = true;
    private String reason;
    private LocalDateTime createdAt;
}
