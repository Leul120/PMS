package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "pack_order_lines", indexes = {
    @Index(name = "idx_pack_lines_pack", columnList = "packId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PackOrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long packId;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private Integer quantity;

    /** Qty confirmed via scan/confirm; must equal quantity to mark line packed. */
    private Integer packedQuantity;

    private boolean packed;
}
