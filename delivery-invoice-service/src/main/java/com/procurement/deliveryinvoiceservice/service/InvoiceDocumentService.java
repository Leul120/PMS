package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.InvoiceDocumentResponse;
import com.procurement.deliveryinvoiceservice.entity.InvoiceDocument;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.repository.InvoiceDocumentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class InvoiceDocumentService {
    private static final long MAX_SIZE_BYTES = 15L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "application/pdf", "application/xml", "text/xml", "image/png", "image/jpeg");
    private static final Set<String> ALLOWED_DOCUMENT_TYPES = Set.of(
        "SUPPLIER_INVOICE", "E_INVOICE_XML", "SUPPORTING_DOCUMENT",
        "DELIVERY_EVIDENCE", "DISPUTE_EVIDENCE", "CREDIT_NOTE", "DEBIT_NOTE");

    private final InvoiceDocumentRepository repository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceAuditService invoiceAuditService;

    @Transactional
    public InvoiceDocumentResponse upload(Long invoiceId, String type, MultipartFile file, Long userId) {
        Invoice invoice = getInvoice(invoiceId);
        validateFile(file);

        try {
            byte[] bytes = file.getBytes();
            String checksum = sha256(bytes);
            return repository.findByInvoiceIdAndChecksumSha256(invoiceId, checksum)
                .map(this::map)
                .orElseGet(() -> store(invoice, type, file, bytes, checksum, userId));
        } catch (IOException e) {
            throw new RuntimeException("Could not read invoice document", e);
        }
    }

    @Transactional(readOnly = true)
    public List<InvoiceDocumentResponse> list(Long invoiceId) {
        getInvoice(invoiceId);
        return repository.findByInvoiceIdOrderByUploadedAtDesc(invoiceId).stream()
            .map(this::map)
            .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDocument download(Long invoiceId, Long documentId) {
        getInvoice(invoiceId);
        InvoiceDocument document = repository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("Invoice document not found: " + documentId));
        if (!document.getInvoiceId().equals(invoiceId)) {
            throw new RuntimeException("Invoice document not found: " + documentId);
        }
        return document;
    }

    private InvoiceDocumentResponse store(
            Invoice invoice,
            String type,
            MultipartFile file,
            byte[] bytes,
            String checksum,
            Long userId) {
        String documentType = normalizeDocumentType(type);
        InvoiceDocument document = new InvoiceDocument();
        document.setTenantId(TenantContext.requireCurrentTenant());
        document.setInvoiceId(invoice.getInvoiceId());
        document.setDocumentType(documentType);
        document.setFilename(safeFilename(file.getOriginalFilename()));
        document.setContentType(normalizeContentType(file.getContentType()));
        document.setSizeBytes(file.getSize());
        document.setChecksumSha256(checksum);
        document.setContent(bytes);
        document.setUploadedBy(userId);
        document.setUploadedAt(LocalDateTime.now());
        InvoiceDocument saved = repository.save(document);
        invoiceAuditService.record(invoice, "DOCUMENT_UPLOADED", invoice.getStatus(), invoice.getStatus(),
            documentType + ": " + saved.getFilename() + " (" + saved.getSizeBytes() + " bytes)");
        return map(saved);
    }

    private Invoice getInvoice(Long invoiceId) {
        return invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("Document file is required");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new RuntimeException("Document exceeds the 15 MB limit");
        }
        String contentType = normalizeContentType(file.getContentType());
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new RuntimeException("Unsupported invoice document type: " + contentType);
        }
        String filename = safeFilename(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        boolean extensionAllowed = filename.endsWith(".pdf") || filename.endsWith(".xml")
            || filename.endsWith(".png") || filename.endsWith(".jpg") || filename.endsWith(".jpeg");
        if (!extensionAllowed) {
            throw new RuntimeException("Document must be a PDF, XML, PNG, JPG, or JPEG file");
        }
    }

    private String normalizeDocumentType(String type) {
        String normalized = type == null || type.isBlank()
            ? "SUPPORTING_DOCUMENT"
            : type.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_DOCUMENT_TYPES.contains(normalized)) {
            throw new RuntimeException("Unsupported document category: " + normalized);
        }
        return normalized;
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) return "application/octet-stream";
        return contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    }

    private String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) return "document";
        try {
            String name = Path.of(originalFilename).getFileName().toString()
                .replaceAll("[\\r\\n\\t]", "_");
            return name.length() > 255 ? name.substring(name.length() - 255) : name;
        } catch (InvalidPathException ex) {
            throw new RuntimeException("Invalid document filename");
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private InvoiceDocumentResponse map(InvoiceDocument document) {
        return InvoiceDocumentResponse.builder()
            .documentId(document.getDocumentId())
            .invoiceId(document.getInvoiceId())
            .documentType(document.getDocumentType())
            .filename(document.getFilename())
            .contentType(document.getContentType())
            .sizeBytes(document.getSizeBytes())
            .checksumSha256(document.getChecksumSha256())
            .uploadedBy(document.getUploadedBy())
            .uploadedAt(document.getUploadedAt())
            .build();
    }

    @Transactional(readOnly = true)
    public void validateEvidenceDocuments(Long invoiceId, java.util.List<Long> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) return;
        for (Long docId : documentIds) {
            InvoiceDocument doc = repository.findById(docId)
                .orElseThrow(() -> new RuntimeException("Evidence document not found: " + docId));
            if (!doc.getInvoiceId().equals(invoiceId)) {
                throw new RuntimeException("Evidence document " + docId + " does not belong to invoice " + invoiceId);
            }
            if (!"DISPUTE_EVIDENCE".equals(doc.getDocumentType())) {
                throw new RuntimeException("Document " + docId + " must be of type DISPUTE_EVIDENCE");
            }
        }
    }

    @Transactional(readOnly = true)
    public void validateAdjustmentDocument(Long invoiceId, Long documentId, String adjustmentType) {
        if (documentId == null) return;
        InvoiceDocument doc = repository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("Adjustment document not found: " + documentId));
        if (!doc.getInvoiceId().equals(invoiceId)) {
            throw new RuntimeException("Document does not belong to this invoice");
        }
        String expected = "CREDIT".equalsIgnoreCase(adjustmentType) ? "CREDIT_NOTE" : "DEBIT_NOTE";
        if (!expected.equals(doc.getDocumentType())) {
            throw new RuntimeException("Document must be of type " + expected);
        }
    }

    @Transactional(readOnly = true)
    public void validateCorrectionDocument(Long invoiceId, Long documentId) {
        if (documentId == null) return;
        InvoiceDocument doc = repository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("Correction document not found: " + documentId));
        if (!doc.getInvoiceId().equals(invoiceId)) {
            throw new RuntimeException("Document does not belong to this invoice");
        }
        String type = doc.getDocumentType();
        if (!"SUPPLIER_INVOICE".equals(type) && !"E_INVOICE_XML".equals(type)) {
            throw new RuntimeException("Correction document must be SUPPLIER_INVOICE or E_INVOICE_XML");
        }
    }

    @Transactional(readOnly = true)
    public long countByType(Long invoiceId, String documentType) {
        return repository.countByInvoiceIdAndDocumentType(invoiceId, documentType);
    }
}
