package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "punchout_cart_lines", indexes = {
    @Index(name = "idx_punchout_cart_session", columnList = "sessionId"),
    @Index(name = "idx_punchout_cart_tenant", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PunchoutCartLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long sessionId;

    private Long inventoryItemId;

    @Column(length = 80)
    private String supplierPartId;

    @Column(length = 200)
    private String itemName;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private Integer quantity = 1;

    @Column(length = 20)
    private String unit = "EA";

    @Column(precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(length = 8)
    private String currency = "USD";

    @Column(length = 80)
    private String category;
}
