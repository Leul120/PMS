package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttachmentResponse {
    private Long id;
    private String entityType;
    private Long entityId;
    private String documentName;
    private String documentCategory;
    private String originalFilename;
    private String contentType;
    private Long uploadedBy;
    private LocalDateTime uploadedAt;
    private Long sizeBytes;
}
