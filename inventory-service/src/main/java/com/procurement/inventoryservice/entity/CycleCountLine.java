package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "cycle_count_lines", indexes = {
    @Index(name = "idx_cycle_count_lines_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_cycle_count_lines_cyclecount_id", columnList = "cycleCountId"),
    @Index(name = "idx_cycle_count_lines_item_id", columnList = "itemId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class CycleCountLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long cycleCountId;

    @Column(nullable = false)
    private Long itemId;

    private String itemCode;

    private Integer systemQuantity;

    private Integer countedQuantity;

    private Integer variance;

    /** Optional lot identity for tracked items (reconcile on post). */
    private String lotNumber;

    /** Optional serial for serial-tracked items (comma-separated if multiple). */
    private String serialNumber;
}
