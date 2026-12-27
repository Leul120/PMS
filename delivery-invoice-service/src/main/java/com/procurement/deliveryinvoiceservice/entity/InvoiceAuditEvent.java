package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

/**
 * Append-only financial audit record. Events are never edited or deleted by
 * application code; corrections are represented by a new event.
 */
@Entity
@Table(name = "invoice_audit_event", indexes = {
    @Index(name = "idx_invoice_audit_tenant_invoice_time", columnList = "tenantId, invoiceId, occurredAt"),
    @Index(name = "idx_invoice_audit_invoice", columnList = "invoiceId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Getter
public class InvoiceAuditEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long invoiceId;

    private Long actorId;

    @Column(nullable = false, length = 80)
    private String eventType;

    @Column(length = 80)
    private String fromStatus;

    @Column(length = 80)
    private String toStatus;

    @Column(nullable = false, length = 2000)
    private String details;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    protected InvoiceAuditEvent() { }

    public static InvoiceAuditEvent create(
            Long tenantId, Long invoiceId, Long actorId, String eventType,
            String fromStatus, String toStatus, String details) {
        InvoiceAuditEvent event = new InvoiceAuditEvent();
        event.tenantId = tenantId;
        event.invoiceId = invoiceId;
        event.actorId = actorId;
        event.eventType = eventType;
        event.fromStatus = fromStatus;
        event.toStatus = toStatus;
        event.details = details == null || details.isBlank() ? "No additional details" : details;
        return event;
    }
}
