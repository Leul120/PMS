package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.entity.OfficialDocumentAsset;
import com.procurement.procurementservice.repository.OfficialDocumentAssetRepository;
import com.procurement.procurementservice.repository.IssuedOfficialDocumentRepository;
import com.procurement.procurementservice.service.OfficialDocumentIssueService;
import com.procurement.procurementservice.dto.OfficialDocumentIssueRequest;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController @RequestMapping("/api/procurement/official-documents") @RequiredArgsConstructor
public class OfficialDocumentController {
 private final OfficialDocumentAssetRepository repository;
 private final OfficialDocumentIssueService issueService;
 private final IssuedOfficialDocumentRepository issuedRepository;
 @GetMapping("/templates") public List<OfficialDocumentAsset> templates() { return repository.findByTenantIdAndAssetTypeOrderByAssetKeyAscVersionDesc(TenantContext.requireCurrentTenant(), "TEMPLATE"); }
 @GetMapping("/stamps") public List<OfficialDocumentAsset> stamps() { return repository.findByTenantIdAndAssetTypeOrderByAssetKeyAscVersionDesc(TenantContext.requireCurrentTenant(), "STAMP"); }
 @PutMapping("/templates") @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
 public OfficialDocumentAsset template(@RequestBody Map<String,String> body) {
  OfficialDocumentAsset a = new OfficialDocumentAsset(); a.setTenantId(TenantContext.requireCurrentTenant()); a.setAssetType("TEMPLATE");
  a.setAssetKey(required(body,"assetKey")); a.setName(required(body,"name")); a.setLanguage(body.get("language")); a.setEditableContent(required(body,"editableContent")); return repository.save(a);
 }
 @PostMapping(value="/stamps", consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
 public OfficialDocumentAsset stamp(@RequestParam String assetKey, @RequestParam String name, @RequestParam MultipartFile file) throws Exception {
  if (file.isEmpty() || file.getSize() > 5*1024*1024 || file.getContentType()==null || !file.getContentType().startsWith("image/")) throw new IllegalArgumentException("Stamp must be an image up to 5MB");
  OfficialDocumentAsset a=new OfficialDocumentAsset(); a.setTenantId(TenantContext.requireCurrentTenant()); a.setAssetType("STAMP"); a.setAssetKey(assetKey.trim().toUpperCase()); a.setName(name.trim()); a.setContentType(file.getContentType()); a.setBinaryContent(file.getBytes()); return repository.save(a);
 }
 @GetMapping("/stamps/{id}/image") public ResponseEntity<byte[]> image(@PathVariable Long id) { OfficialDocumentAsset a=repository.findByIdAndTenantId(id,TenantContext.requireCurrentTenant()).orElseThrow(()->new IllegalArgumentException("Stamp not found")); return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType())).body(a.getBinaryContent()); }
 @PostMapping("/issue") public Map<String,Object> issue(@jakarta.validation.Valid @RequestBody OfficialDocumentIssueRequest body, org.springframework.security.core.Authentication auth) {
  Long id=issueService.issue(TenantContext.requireCurrentTenant(),body.getTemplateId(),body.getStampId(),body.getTransitionId(),body.getEntityType(),body.getEntityId(),body.getVariables(),body.getSignatories(),(Long)auth.getPrincipal()).getId(); return Map.of("id",id);
 }
 @GetMapping("/issued/{id}/pdf") public ResponseEntity<byte[]> issued(@PathVariable Long id) { var d=issuedRepository.findByIdAndTenantId(id,TenantContext.requireCurrentTenant()).orElseThrow(()->new IllegalArgumentException("Issued document not found")); return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+d.getReferenceNumber()+".pdf\"").contentType(MediaType.APPLICATION_PDF).body(d.getPdfContent()); }
 private String required(Map<String,String> body,String key) { String value=body.get(key); if(value==null||value.isBlank()) throw new IllegalArgumentException(key+" is required"); return value.trim(); }
}
