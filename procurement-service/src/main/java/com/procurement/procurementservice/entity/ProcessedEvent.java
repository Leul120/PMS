package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "processed_events", indexes = {
    @Index(name = "idx_proc_events_tenant", columnList = "tenantId")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_proc_events_key", columnNames = {"tenantId", "eventKey"})
})
@Data
public class ProcessedEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 255)
    private String eventKey;

    @Column(nullable = false, length = 120)
    private String topic;

    private String aggregateType;
    private Long aggregateId;

    @CreationTimestamp
    private LocalDateTime processedAt;
}
