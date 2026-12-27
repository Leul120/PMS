package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceDocumentRepository extends JpaRepository<InvoiceDocument, Long> {
    List<InvoiceDocument> findByInvoiceIdOrderByUploadedAtDesc(Long invoiceId);
    Optional<InvoiceDocument> findByInvoiceIdAndChecksumSha256(Long invoiceId, String checksumSha256);
    long countByInvoiceIdAndDocumentType(Long invoiceId, String documentType);
}
