package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_payment", indexes = {
    @Index(name = "idx_payment_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_payment_invoice_id", columnList = "invoiceId"),
    @Index(name = "idx_payment_tenant_invoice", columnList = "tenantId, invoiceId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoicePayment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentId;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long invoiceId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false)
    private LocalDateTime paidAt;

    /** WIRE | CHEQUE | CARD | OTHER */
    @Column(nullable = false, length = 32)
    private String method;

    @Column(length = 128)
    private String reference;

    @Column(length = 1000)
    private String notes;

    private Long recordedBy;

    /** Payment run that created this ledger entry; null for legacy/manual payments. */
    private Long paymentBatchId;
}
