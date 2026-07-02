package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "attribute_definitions", indexes = {
    @Index(name = "idx_attribute_defs_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_attribute_defs_tenant_entity_type", columnList = "tenantId, entityType")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_attribute_defs_tenant_entity_key",
        columnNames = {"tenantId", "entityType", "attrKey"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class AttributeDefinition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** ITEM | LOCATION | MOVEMENT */
    @Column(nullable = false)
    private String entityType;

    @Column(nullable = false)
    private String attrKey;

    private String label;

    /** STRING | NUMBER | BOOLEAN | DATE | SELECT */
    @Column(nullable = false)
    private String dataType;

    @Column(nullable = false)
    private boolean required = false;

    @Column(columnDefinition = "TEXT")
    private String optionsJson;

    @Column(columnDefinition = "TEXT")
    private String visibleToRoles;

    private java.math.BigDecimal minValue;
    private java.math.BigDecimal maxValue;
    private Integer minLength;
    private Integer maxLength;
    private String pattern;

    private int sortOrder;
}
