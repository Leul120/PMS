package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "uom_conversions", indexes = {
    @Index(name = "idx_uom_conversions_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_uom_conversions_tenant_item", columnList = "tenantId, itemId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_uom_conversions_tenant_item_from_to",
        columnNames = {"tenantId", "itemId", "fromUom", "toUom"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class UomConversion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private String fromUom;

    @Column(nullable = false)
    private String toUom;

    @Column(nullable = false, precision = 19, scale = 6)
    private BigDecimal factor;
}
