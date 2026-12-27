package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvoiceAuditEventRepository extends JpaRepository<InvoiceAuditEvent, Long> {
    List<InvoiceAuditEvent> findByInvoiceIdOrderByOccurredAtAsc(Long invoiceId);
}
