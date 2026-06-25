package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "PurchaseOrderLine", indexes = {
    @Index(name = "idx_po_line_tenant_id", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseOrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long lineId;

    @Column(nullable = false)
    private Long tenantId;

    @ManyToOne
    @JoinColumn(name = "poId")
    private PurchaseOrder po;

    private String itemCode;

    private String itemName;

    private String description;

    private Integer quantity;

    /** Cumulative quantity received across deliveries (defaults to 0). */
    private Integer receivedQuantity = 0;

    private String unit;

    private BigDecimal unitPrice;

    private String category; // IT, Construction, Stationery, etc.

    private Integer lineNumber;

    /** Optional link to inventory item master (copied from requisition when present). */
    private Long inventoryItemId;
}
