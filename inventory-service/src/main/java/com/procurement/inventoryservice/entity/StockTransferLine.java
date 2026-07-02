package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "stock_transfer_lines", indexes = {
    @Index(name = "idx_transfer_lines_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_transfer_lines_transfer_id", columnList = "transferId"),
    @Index(name = "idx_transfer_lines_item_id", columnList = "itemId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockTransferLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long transferId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    @Column(nullable = false)
    private Integer quantity;

    /** Qty removed from source on ship (defaults to quantity). */
    private Integer shippedQuantity;

    /** Qty added at destination on receive (defaults to shippedQuantity). */
    private Integer receivedQuantity;

    private String lotNumber;
}
