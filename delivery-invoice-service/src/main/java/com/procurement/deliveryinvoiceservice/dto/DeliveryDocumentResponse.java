package com.procurement.deliveryinvoiceservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class DeliveryDocumentResponse {
    private Long documentId;
    private Long deliveryId;
    private String documentType;
    private String filename;
    private String contentType;
    private Long sizeBytes;
    private String checksumSha256;
    private Long uploadedBy;
    private LocalDateTime uploadedAt;
}
