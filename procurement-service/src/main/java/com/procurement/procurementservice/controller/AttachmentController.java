package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.AttachmentResponse;
import com.procurement.procurementservice.entity.ProcurementAttachment;
import com.procurement.procurementservice.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/procurement/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @GetMapping
    public ResponseEntity<List<AttachmentResponse>> list(
            @RequestParam String entityType,
            @RequestParam Long entityId) {
        return ResponseEntity.ok(attachmentService.list(entityType, entityId));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> upload(
            @RequestParam String entityType,
            @RequestParam Long entityId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String documentName,
            @RequestParam(required = false) String documentCategory) {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ResponseEntity.ok(attachmentService.upload(
            entityType, entityId, file, documentName, documentCategory, userId));
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        ProcurementAttachment a = attachmentService.getForDownload(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + (a.getOriginalFilename() != null ? a.getOriginalFilename() : "file") + "\"")
            .contentType(MediaType.parseMediaType(
                a.getContentType() != null ? a.getContentType() : "application/octet-stream"))
            .body(a.getFileContent());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        attachmentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
