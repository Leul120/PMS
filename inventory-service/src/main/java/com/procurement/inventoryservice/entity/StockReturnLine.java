package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "stock_return_lines", indexes = {
    @Index(name = "idx_return_lines_return", columnList = "returnId"),
    @Index(name = "idx_return_lines_item", columnList = "itemId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class StockReturnLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long returnId;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private Integer quantity;

    private String lotNumber;
    private String serialNumber;
}
