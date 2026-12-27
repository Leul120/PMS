package com.procurement.deliveryinvoiceservice.controller;

import com.procurement.deliveryinvoiceservice.dto.EInvoiceDraftResponse;
import com.procurement.deliveryinvoiceservice.dto.InvoiceDocumentResponse;
import com.procurement.deliveryinvoiceservice.entity.InvoiceDocument;
import com.procurement.deliveryinvoiceservice.service.EInvoiceService;
import com.procurement.deliveryinvoiceservice.service.InvoiceDocumentService;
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
public class InvoiceDocumentController {
    private final InvoiceDocumentService documentService;
    private final EInvoiceService eInvoiceService;

    @PostMapping(value = "/e-invoices/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<EInvoiceDraftResponse> parseEInvoice(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(eInvoiceService.parse(file));
    }

    @PostMapping(value = "/invoices/{invoiceId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<InvoiceDocumentResponse> upload(
            @PathVariable Long invoiceId,
            @RequestParam(value = "documentType", required = false) String documentType,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(documentService.upload(invoiceId, documentType, file, currentUserId()));
    }

    @GetMapping("/invoices/{invoiceId}/documents")
    public ResponseEntity<List<InvoiceDocumentResponse>> list(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(documentService.list(invoiceId));
    }

    @GetMapping("/invoices/{invoiceId}/documents/{documentId}/file")
    public ResponseEntity<byte[]> download(@PathVariable Long invoiceId, @PathVariable Long documentId) {
        InvoiceDocument document = documentService.download(invoiceId, documentId);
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
