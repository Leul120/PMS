package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAuditEvent;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InvoiceAuditService {
    private final InvoiceAuditEventRepository repository;

    @Transactional
    public void record(Invoice invoice, String eventType, String fromStatus, String toStatus, String details) {
        repository.save(InvoiceAuditEvent.create(
            invoice.getTenantId(), invoice.getInvoiceId(), currentActorId(),
            eventType, fromStatus, toStatus, details));
    }

    @Transactional(readOnly = true)
    public List<InvoiceAuditEvent> history(Long invoiceId) {
        return repository.findByInvoiceIdOrderByOccurredAtAsc(invoiceId);
    }

    private Long currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getPrincipal() == null) return null;
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long id) return id;
        try {
            return Long.valueOf(principal.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
