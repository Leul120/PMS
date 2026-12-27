package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "DeliveryLine", indexes = {
    @Index(name = "idx_delivery_line_tenant_id", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class DeliveryLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long deliveryLineId;

    @Column(nullable = false)
    private Long tenantId;

    /** Authoritative procurement-service line ID. */
    private Long poLineId;

    @ManyToOne
    @JoinColumn(name = "deliveryId")
    private Delivery delivery;

    private String itemCode;

    private String itemName;

    private Integer quantityOrdered;

    private Integer quantityDelivered;

    private String unit;

    private String lotNumber;

    private Long locationId;

    /** ACCEPTED | ACCEPTED_WITH_ISSUES | REJECTED */
    private String acceptanceStatus;

    private Integer quantityAccepted;

    private Integer quantityRejected;

    private String rejectionReason;

    private String serialNumbers;

    private java.time.LocalDate expiryDate;
}
