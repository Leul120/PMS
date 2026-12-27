package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.DeliveryDocumentResponse;
import com.procurement.deliveryinvoiceservice.entity.Delivery;
import com.procurement.deliveryinvoiceservice.entity.DeliveryDocument;
import com.procurement.deliveryinvoiceservice.repository.DeliveryDocumentRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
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
public class DeliveryDocumentService {
    private static final long MAX_SIZE_BYTES = 15L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "application/pdf", "application/xml", "text/xml", "image/png", "image/jpeg");
    private static final Set<String> ALLOWED_DOCUMENT_TYPES = Set.of(
        "DELIVERY_NOTE", "GRN", "SUPPORTING_DOCUMENT");

    private final DeliveryDocumentRepository repository;
    private final DeliveryRepository deliveryRepository;

    @Transactional
    public DeliveryDocumentResponse upload(Long deliveryId, String type, MultipartFile file, Long userId) {
        Delivery delivery = getDelivery(deliveryId);
        validateFile(file);

        try {
            byte[] bytes = file.getBytes();
            String checksum = sha256(bytes);
            return repository.findByDeliveryIdAndChecksumSha256(deliveryId, checksum)
                .map(this::map)
                .orElseGet(() -> store(delivery, type, file, bytes, checksum, userId));
        } catch (IOException e) {
            throw new RuntimeException("Could not read delivery document", e);
        }
    }

    @Transactional(readOnly = true)
    public List<DeliveryDocumentResponse> list(Long deliveryId) {
        getDelivery(deliveryId);
        return repository.findByDeliveryIdOrderByUploadedAtDesc(deliveryId).stream()
            .map(this::map)
            .toList();
    }

    @Transactional(readOnly = true)
    public DeliveryDocument download(Long deliveryId, Long documentId) {
        getDelivery(deliveryId);
        DeliveryDocument document = repository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("Delivery document not found: " + documentId));
        if (!document.getDeliveryId().equals(deliveryId)) {
            throw new RuntimeException("Delivery document not found: " + documentId);
        }
        return document;
    }

    private DeliveryDocumentResponse store(
            Delivery delivery,
            String type,
            MultipartFile file,
            byte[] bytes,
            String checksum,
            Long userId) {
        DeliveryDocument document = new DeliveryDocument();
        document.setTenantId(TenantContext.requireCurrentTenant());
        document.setDeliveryId(delivery.getDeliveryId());
        document.setDocumentType(normalizeDocumentType(type));
        document.setFilename(safeFilename(file.getOriginalFilename()));
        document.setContentType(normalizeContentType(file.getContentType()));
        document.setSizeBytes(file.getSize());
        document.setChecksumSha256(checksum);
        document.setContent(bytes);
        document.setUploadedBy(userId);
        document.setUploadedAt(LocalDateTime.now());
        return map(repository.save(document));
    }

    private Delivery getDelivery(Long deliveryId) {
        return deliveryRepository.findById(deliveryId)
            .orElseThrow(() -> new RuntimeException("Delivery not found: " + deliveryId));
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
            throw new RuntimeException("Unsupported delivery document type: " + contentType);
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

    private DeliveryDocumentResponse map(DeliveryDocument document) {
        return DeliveryDocumentResponse.builder()
            .documentId(document.getDocumentId())
            .deliveryId(document.getDeliveryId())
            .documentType(document.getDocumentType())
            .filename(document.getFilename())
            .contentType(document.getContentType())
            .sizeBytes(document.getSizeBytes())
            .checksumSha256(document.getChecksumSha256())
            .uploadedBy(document.getUploadedBy())
            .uploadedAt(document.getUploadedAt())
            .build();
    }
}
