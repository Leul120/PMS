package com.procurement.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Transactional outbox — write in same TX as domain changes; poller publishes to Kafka.
 */
@Entity
@Table(name = "outbox_events", indexes = {
    @Index(name = "idx_outbox_status_created", columnList = "status, createdAt"),
    @Index(name = "idx_outbox_tenant", columnList = "tenantId")
})
@Data
public class OutboxEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 120)
    private String topic;

    /** Optional Kafka message key. */
    private String messageKey;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    /** PENDING | SENT | FAILED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    private String lastError;

    private int attempts = 0;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime sentAt;
}
