package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_correction", indexes = {
    @Index(name = "idx_invoice_correction_invoice", columnList = "tenantId, invoiceId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceCorrection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long correctionId;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long invoiceId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal previousAmount;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal correctedAmount;

    private String vendorInvoiceNumber;

    @Column(nullable = false, length = 1000)
    private String reason;

    private Long documentId;

    @Column(nullable = false)
    private Long submittedBy;

    @Column(nullable = false)
    private LocalDateTime submittedAt;
}
