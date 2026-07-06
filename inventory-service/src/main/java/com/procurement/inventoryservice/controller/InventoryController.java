package com.procurement.inventoryservice.controller;

import com.procurement.inventoryservice.dto.*;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.service.InventoryCsvService;
import com.procurement.inventoryservice.service.InventoryService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    private final InventoryCsvService inventoryCsvService;

    @GetMapping
    public ResponseEntity<PagedResponse<InventoryItem>> getAllItems(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String location,
            @RequestParam(required = false, defaultValue = "ALL") InventoryStockStatus stockStatus,
            @RequestParam(required = false, defaultValue = "name-asc") String sort) {
        return ResponseEntity.ok(
            inventoryService.getAllItems(page, size, search, category, location, stockStatus, sort));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv() {
        String csv = inventoryCsvService.exportCsv();
        byte[] bytes = csv.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"inventory-export.csv\"")
            .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
            .body(bytes);
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> importTemplate() {
        String csv = inventoryCsvService.templateCsv();
        byte[] bytes = csv.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"inventory-import-template.csv\"")
            .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
            .body(bytes);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CsvImportResult> importCsv(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(inventoryCsvService.importCsv(file));
    }

    @GetMapping("/stats")
    public ResponseEntity<InventoryStatsResponse> getStats() {
        return ResponseEntity.ok(inventoryService.getStats());
    }

    @GetMapping("/filter-options")
    public ResponseEntity<InventoryFilterOptionsResponse> getFilterOptions() {
        return ResponseEntity.ok(inventoryService.getFilterOptions());
    }

    @GetMapping("/{id}")
    public ResponseEntity<InventoryItem> getItemById(@PathVariable Long id) {
        return ResponseEntity.ok(inventoryService.getItemById(id));
    }

    @PostMapping
    public ResponseEntity<InventoryItem> createItem(@Valid @RequestBody InventoryItemRequest request) {
        return ResponseEntity.ok(inventoryService.createItem(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<InventoryItem> updateItem(
            @PathVariable Long id,
            @Valid @RequestBody InventoryItemRequest request) {
        return ResponseEntity.ok(inventoryService.updateItem(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable Long id) {
        inventoryService.deleteItem(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/adjust")
    public ResponseEntity<InventoryItem> adjustStock(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            HttpServletRequest httpRequest) {
        AdjustStockRequest request = new AdjustStockRequest();
        Object qty = body.get("quantityChange");
        if (qty == null) return ResponseEntity.badRequest().build();
        request.setQuantityChange(qty instanceof Number n ? n.intValue() : Integer.parseInt(qty.toString()));
        if (body.get("reasonCode") != null) request.setReasonCode(body.get("reasonCode").toString());
        if (body.get("notes") != null) request.setNotes(body.get("notes").toString());
        if (body.get("locationId") != null) {
            request.setLocationId(Long.parseLong(body.get("locationId").toString()));
        }
        return ResponseEntity.ok(inventoryService.adjustStock(
            id,
            request,
            httpRequest != null ? httpRequest.getHeader("Authorization") : null
        ));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<List<InventoryItem>> getLowStockItems() {
        return ResponseEntity.ok(inventoryService.getLowStockItems());
    }

    @PostMapping("/receipts")
    public ResponseEntity<InventoryItem> receive(
            @Valid @RequestBody ManualReceiptRequest request,
            Authentication auth) {
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(inventoryService.receiveStock(request, userId));
    }

    @PostMapping("/issues")
    public ResponseEntity<InventoryItem> issue(
            @Valid @RequestBody IssueStockRequest request,
            Authentication auth) {
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(inventoryService.issueStock(request, userId));
    }
}
