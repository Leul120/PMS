package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "kit_components", indexes = {
    @Index(name = "idx_kit_components_tenant", columnList = "tenantId"),
    @Index(name = "idx_kit_components_kit", columnList = "tenantId, kitItemId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_kit_component", columnNames = {"tenantId", "kitItemId", "componentItemId"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class KitComponent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long kitItemId;

    private String kitItemCode;

    @Column(nullable = false)
    private Long componentItemId;

    private String componentItemCode;

    /** How many component units are consumed per 1 kit assembled/issued. */
    @Column(nullable = false)
    private Integer quantityPerKit;

    private String notes;
}
