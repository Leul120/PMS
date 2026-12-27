package com.procurement.deliveryinvoiceservice.controller;

import com.procurement.deliveryinvoiceservice.dto.DeliveryDocumentResponse;
import com.procurement.deliveryinvoiceservice.entity.DeliveryDocument;
import com.procurement.deliveryinvoiceservice.service.DeliveryDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeliveryDocumentController {
    private final DeliveryDocumentService documentService;

    @PostMapping(value = "/deliveries/{deliveryId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DeliveryDocumentResponse> upload(
            @PathVariable Long deliveryId,
            @RequestParam(value = "documentType", required = false) String documentType,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(documentService.upload(deliveryId, documentType, file, currentUserId()));
    }

    @GetMapping("/deliveries/{deliveryId}/documents")
    public ResponseEntity<List<DeliveryDocumentResponse>> list(@PathVariable Long deliveryId) {
        return ResponseEntity.ok(documentService.list(deliveryId));
    }

    @GetMapping("/deliveries/{deliveryId}/documents/{documentId}/file")
    public ResponseEntity<byte[]> download(@PathVariable Long deliveryId, @PathVariable Long documentId) {
        DeliveryDocument document = documentService.download(deliveryId, documentId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(document.getContentType()));
        headers.setContentLength(document.getSizeBytes());
        headers.setContentDisposition(ContentDisposition.attachment()
            .filename(document.getFilename(), StandardCharsets.UTF_8)
            .build());
        return ResponseEntity.ok().headers(headers).body(document.getContent());
    }

    private Long currentUserId() {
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
