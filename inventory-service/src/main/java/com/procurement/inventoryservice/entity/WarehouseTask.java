package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "warehouse_tasks", indexes = {
    @Index(name = "idx_wh_tasks_tenant_status", columnList = "tenantId, status"),
    @Index(name = "idx_wh_tasks_assigned", columnList = "tenantId, assignedTo"),
    @Index(name = "idx_wh_tasks_ref", columnList = "referenceType, referenceId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class WarehouseTask {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 40)
    private String taskNumber;

    /** RECEIVE | PUTAWAY | PICK | PACK | SHIP | COUNT | REPLENISH */
    @Column(nullable = false, length = 30)
    private String type;

    /** OPEN | ASSIGNED | IN_PROGRESS | COMPLETED | CANCELLED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    private int priority = 0;

    private Long locationId;
    private Long toLocationId;

    private String referenceType;
    private Long referenceId;

    private Long itemId;
    private String itemCode;
    private Integer quantity;

    private Long assignedTo;
    private LocalDateTime dueAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;

    @Column(length = 500)
    private String notes;

    private Long createdBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
