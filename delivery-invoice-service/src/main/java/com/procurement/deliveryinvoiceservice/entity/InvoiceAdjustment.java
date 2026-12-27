package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Credit/debit note linked to an invoice; applied credits reduce the payable balance. */
@Entity
@Table(name = "invoice_adjustment", indexes = @Index(name = "idx_invoice_adjustment_invoice", columnList = "tenantId, invoiceId"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceAdjustment {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long adjustmentId;
  @Column(nullable = false) private Long tenantId;
  @Column(nullable = false) private Long invoiceId;
  @Column(nullable = false, length = 16) private String type; // CREDIT | DEBIT
  @Column(nullable = false, precision = 19, scale = 4) private BigDecimal amount;
  @Column(nullable = false, length = 128) private String reference;
  @Column(nullable = false, length = 1000) private String reason;
  @Column(nullable = false, length = 16) private String status = "PENDING"; // PENDING | APPLIED | REJECTED
  private Long documentId;
  @Column(nullable = false) private Long createdBy;
  @Column(nullable = false) private LocalDateTime createdAt;
  private Long resolvedBy;
  private LocalDateTime resolvedAt;
}
