package com.procurement.deliveryinvoiceservice.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

/** A billed line, optionally linked to the PO and goods-receipt lines it settles. */
@Entity
@Table(name = "invoice_line", indexes = {
    @Index(name = "idx_invoice_line_tenant", columnList = "tenantId"),
    @Index(name = "idx_invoice_line_invoice", columnList = "invoiceId"),
    @Index(name = "idx_invoice_line_delivery", columnList = "deliveryLineId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceLineId;

    @Column(nullable = false)
    private Long tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoiceId", nullable = false)
    @JsonBackReference
    private Invoice invoice;

    /** External PO-line identifier, when supplied by procurement-service. */
    private Long poLineId;

    /** Local goods-receipt line that this billed line relates to. */
    private Long deliveryLineId;

    @Column(nullable = false, length = 128)
    private String itemCode;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal lineAmount;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;
}
