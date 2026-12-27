package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

/** Return-to-vendor authorization tied to a specific accepted/rejected receipt line. */
@Entity
@Table(name = "delivery_return", indexes = {
    @Index(name = "idx_delivery_return_tenant", columnList = "tenantId"),
    @Index(name = "idx_delivery_return_line", columnList = "deliveryLineId"),
    @Index(name = "idx_delivery_return_status", columnList = "status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class DeliveryReturn {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long returnId;
    @Version private Long version;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long deliveryId;
    @Column(nullable = false) private Long deliveryLineId;
    @Column(nullable = false) private Integer quantity;
    @Column(nullable = false, length = 40) private String status; // REQUESTED | AUTHORIZED | SHIPPED | RECEIVED_BY_VENDOR | CANCELLED
    @Column(nullable = false, length = 1000) private String reason;
    private String rmaNumber;
    private String replacementReference;
    private Long requestedBy;
    private Long authorizedBy;
    private LocalDateTime requestedAt;
    private LocalDateTime authorizedAt;
    private LocalDateTime shippedAt;
    private LocalDateTime vendorReceivedAt;
}
