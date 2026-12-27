package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.AttachmentResponse;
import com.procurement.procurementservice.entity.ProcurementAttachment;
import com.procurement.procurementservice.repository.ProcurementAttachmentRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class AttachmentService {

    private static final long MAX_BYTES = 10 * 1024 * 1024;
    private static final Set<String> ALLOWED = Set.of(
        "application/pdf",
        "image/png",
        "image/jpeg",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/msword",
        "text/plain"
    );

    private final ProcurementAttachmentRepository attachmentRepository;

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(String entityType, Long entityId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return attachmentRepository
            .findByTenantIdAndEntityTypeAndEntityIdOrderByUploadedAtDesc(
                tenantId, entityType.trim().toUpperCase(), entityId)
            .stream().map(this::toResponse).toList();
    }

    @Transactional
    public AttachmentResponse upload(String entityType, Long entityId, MultipartFile file,
                                     String documentName, String documentCategory, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("File is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new RuntimeException("File exceeds 10MB limit");
        }
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
        if (!ALLOWED.contains(contentType)) {
            throw new RuntimeException("Unsupported content type: " + contentType);
        }
        Long tenantId = TenantContext.requireCurrentTenant();
        try {
            ProcurementAttachment a = new ProcurementAttachment();
            a.setTenantId(tenantId);
            a.setEntityType(entityType.trim().toUpperCase());
            a.setEntityId(entityId);
            a.setDocumentName(documentName != null && !documentName.isBlank()
                ? documentName : file.getOriginalFilename());
            a.setDocumentCategory(documentCategory != null && !documentCategory.isBlank()
                ? documentCategory.trim().toUpperCase() : null);
            a.setOriginalFilename(file.getOriginalFilename());
            a.setContentType(contentType);
            a.setFileContent(file.getBytes());
            a.setUploadedBy(userId);
            a.setUploadedAt(LocalDateTime.now());
            return toResponse(attachmentRepository.save(a));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to store attachment: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public ProcurementAttachment getForDownload(Long id) {
        return attachmentRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Attachment not found"));
    }

    @Transactional
    public void delete(Long id) {
        if (!attachmentRepository.existsById(id)) {
            throw new RuntimeException("Attachment not found");
        }
        attachmentRepository.deleteById(id);
    }

    private AttachmentResponse toResponse(ProcurementAttachment a) {
        return AttachmentResponse.builder()
            .id(a.getId())
            .entityType(a.getEntityType())
            .entityId(a.getEntityId())
            .documentName(a.getDocumentName())
            .documentCategory(a.getDocumentCategory())
            .originalFilename(a.getOriginalFilename())
            .contentType(a.getContentType())
            .uploadedBy(a.getUploadedBy())
            .uploadedAt(a.getUploadedAt())
            .sizeBytes(a.getFileContent() != null ? (long) a.getFileContent().length : 0L)
            .build();
    }
}
