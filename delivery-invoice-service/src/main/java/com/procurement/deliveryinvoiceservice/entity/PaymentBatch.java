package com.procurement.deliveryinvoiceservice.entity;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Controlled payment run: DRAFT → APPROVED → EXECUTED (or CANCELLED). */
@Entity
@Table(name = "payment_batch", indexes = {
    @Index(name = "idx_payment_batch_tenant_status", columnList = "tenantId, status"),
    @Index(name = "idx_payment_batch_scheduled", columnList = "scheduledPaymentDate")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PaymentBatch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentBatchId;

    @Version
    private Long version;

    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false, unique = true, length = 64) private String batchNumber;
    @Column(nullable = false, length = 32) private String status;
    @Column(nullable = false, length = 8) private String currency;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal totalAmount;
    @Column(nullable = false) private LocalDate scheduledPaymentDate;
    private Long createdBy;
    private Long approvedBy;
    private LocalDateTime approvedAt;
    private Long executedBy;
    private LocalDateTime executedAt;
    @Column(length = 1000) private String notes;

    @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<PaymentBatchItem> items = new ArrayList<>();
}
