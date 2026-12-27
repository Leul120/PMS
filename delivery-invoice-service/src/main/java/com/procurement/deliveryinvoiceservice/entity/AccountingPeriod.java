package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_accounting_period", indexes = {
    @Index(name = "idx_invoice_period_tenant_dates", columnList = "tenantId, startDate, endDate")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class AccountingPeriod {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long periodId;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private String name;
    @Column(nullable = false) private LocalDate startDate;
    @Column(nullable = false) private LocalDate endDate;
    @Column(nullable = false) private String status = "OPEN";
    private Long changedBy;
    private LocalDateTime changedAt;
}
