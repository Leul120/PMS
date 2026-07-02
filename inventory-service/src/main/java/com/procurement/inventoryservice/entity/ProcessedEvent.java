package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Consumer inbox — unique processing key prevents Kafka at-least-once double application.
 */
@Entity
@Table(name = "processed_events", indexes = {
    @Index(name = "idx_processed_events_tenant", columnList = "tenantId"),
    @Index(name = "idx_processed_events_processed_at", columnList = "processedAt")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_processed_events_key", columnNames = {"tenantId", "eventKey"})
})
@Data
public class ProcessedEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    /** e.g. delivery.completed:123 or po.approved:456 */
    @Column(nullable = false, length = 255)
    private String eventKey;

    @Column(nullable = false, length = 120)
    private String topic;

    private String aggregateType;
    private Long aggregateId;

    @CreationTimestamp
    private LocalDateTime processedAt;
}
