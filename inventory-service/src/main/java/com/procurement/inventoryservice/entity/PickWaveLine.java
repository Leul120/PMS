package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "pick_wave_lines", indexes = {
    @Index(name = "idx_wave_lines_wave", columnList = "waveId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class PickWaveLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long waveId;

    @Column(nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private Integer quantity;

    private Long locationId;
    private boolean picked;
}
