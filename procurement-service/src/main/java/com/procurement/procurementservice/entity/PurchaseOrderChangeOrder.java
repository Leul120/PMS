package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "purchase_order_change_orders", indexes = {
    @Index(name = "idx_co_tenant", columnList = "tenantId"),
    @Index(name = "idx_co_po", columnList = "purchaseOrderId"),
    @Index(name = "idx_co_status", columnList = "tenantId, status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseOrderChangeOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long purchaseOrderId;

    /** Per-PO sequence (1, 2, …). */
    @Column(nullable = false)
    private Integer changeNumber;

    @Column(nullable = false, length = 30)
    private String status = "DRAFT";

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    private Long proposedVendorId;

    @Column(precision = 19, scale = 2)
    private BigDecimal proposedTotalAmount;

    private LocalDate proposedExpectedDeliveryDate;

    private String proposedCostCenter;

    private String proposedGlAccount;

    private Long createdBy;

    private LocalDateTime createdAt = LocalDateTime.now();

    private Long approvedBy;

    private LocalDateTime approvedAt;

    private LocalDateTime appliedAt;

    private Integer currentApprovalLevel = 1;
}
