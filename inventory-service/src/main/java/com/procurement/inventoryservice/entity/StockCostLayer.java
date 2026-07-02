package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "stock_cost_layers", indexes = {
    @Index(name = "idx_cost_layers_tenant_item", columnList = "tenantId, itemId"),
    @Index(name = "idx_cost_layers_received", columnList = "tenantId, itemId, receivedAt")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockCostLayer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    @Column(nullable = false)
    private Integer remainingQuantity;

    @Column(nullable = false, precision = 19, scale = 6)
    private BigDecimal unitCost;

    private Long sourceMovementId;

    @CreationTimestamp
    private LocalDateTime receivedAt;
}
