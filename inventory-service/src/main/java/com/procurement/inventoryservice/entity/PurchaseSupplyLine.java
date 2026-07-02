package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "purchase_supply_lines", indexes = {
    @Index(name = "idx_psl_supply", columnList = "supplyId"),
    @Index(name = "idx_psl_tenant_item", columnList = "tenantId, itemCode"),
    @Index(name = "idx_psl_tenant_status", columnList = "tenantId, status")
})
@Data
public class PurchaseSupplyLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** Denormalized for queries without joining header. */
    private Long poId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplyId", nullable = false)
    private PurchaseSupply supply;

    private Long itemId;

    @Column(nullable = false)
    private String itemCode;

    private String itemName;

    @Column(nullable = false)
    private Integer qtyOrdered = 0;

    @Column(nullable = false)
    private Integer qtyReceived = 0;

    @Column(nullable = false)
    private Integer qtyCancelled = 0;

    @Column(precision = 19, scale = 6)
    private BigDecimal unitCost;

    private String unit;

    private Long destinationLocationId;

    private LocalDate eta;

    /** OPEN | PARTIAL | CLOSED | CANCELLED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Remaining expected inbound qty. */
    public int remaining() {
        return Math.max(0, qtyOrdered - qtyReceived - qtyCancelled);
    }
}
