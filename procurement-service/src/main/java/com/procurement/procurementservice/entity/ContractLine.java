package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "contract_lines", indexes = {
    @Index(name = "idx_contract_line_contract", columnList = "contractId"),
    @Index(name = "idx_contract_line_tenant", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContractLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long contractId;

    private Integer lineNumber = 1;

    @Column(length = 80)
    private String itemCode;

    @Column(nullable = false, length = 200)
    private String itemName;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private Integer quantity = 1;

    /** Remaining releasable quantity. */
    @Column(nullable = false)
    private Integer remainingQuantity = 1;

    @Column(length = 20)
    private String unit = "EA";

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    /** Optional list / market price used for savings vs contracted unitPrice. */
    @Column(precision = 19, scale = 4)
    private BigDecimal baselineUnitPrice;

    @Column(length = 80)
    private String category;

    private Long inventoryItemId;
}
