package com.procurement.deliveryinvoiceservice.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "payment_batch_item", uniqueConstraints = {
    @UniqueConstraint(name = "uk_payment_batch_invoice", columnNames = {"paymentBatchId", "invoiceId"})
}, indexes = @Index(name = "idx_payment_batch_item_invoice", columnList = "invoiceId"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PaymentBatchItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentBatchItemId;
    @Column(nullable = false) private Long tenantId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paymentBatchId", nullable = false)
    @JsonBackReference
    private PaymentBatch batch;
    @Column(nullable = false) private Long invoiceId;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal amount;
}
