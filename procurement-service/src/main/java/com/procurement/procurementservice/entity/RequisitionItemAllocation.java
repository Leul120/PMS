package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "requisition_item_allocations", indexes = {
    @Index(name = "idx_alloc_tenant", columnList = "tenantId"),
    @Index(name = "idx_alloc_item", columnList = "requisitionItemId"),
    @Index(name = "idx_alloc_rfq", columnList = "rfqId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class RequisitionItemAllocation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long requisitionId;

    @Column(nullable = false)
    private Long requisitionItemId;

    private Long rfqId;

    @Column(nullable = false)
    private Integer quantityAllocated;

    private Long allocatedBy;

    private LocalDateTime allocatedAt = LocalDateTime.now();
}
