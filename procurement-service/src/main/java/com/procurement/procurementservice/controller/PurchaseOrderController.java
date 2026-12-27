package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.infrastructure.client.VendorClient;
import com.procurement.procurementservice.service.PurchaseOrderPdfService;
import com.procurement.procurementservice.service.PurchaseOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/purchase-orders")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService poService;
    private final PurchaseOrderPdfService pdfService;
    private final VendorClient vendorClient;

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof Long id) return id;
        try {
            return Long.parseLong(principal.toString());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid principal");
        }
    }

    private String currentUserRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No role on authentication token");
        }
        return auth.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .filter(a -> a != null && a.startsWith("ROLE_"))
            .map(a -> a.substring("ROLE_".length()))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.FORBIDDEN, "No role on authentication token"));
    }

    @PostMapping
    public ResponseEntity<PurchaseOrderResponse> createPO(
            @Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.ok(poService.createPurchaseOrder(request, currentUserId()));
    }

    @GetMapping
    public ResponseEntity<PagedResponse<PurchaseOrderResponse>> getAllPOs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String statuses,
            @RequestParam(required = false) List<Long> vendorIds,
            @RequestParam(required = false, defaultValue = "id-desc") String sort) {
        return ResponseEntity.ok(poService.getAllPurchaseOrders(
            page, size, search, status, statuses, vendorIds, sort));
    }

    @GetMapping("/{poId}")
    public ResponseEntity<PurchaseOrderResponse> getPO(@PathVariable Long poId) {
        return ResponseEntity.ok(poService.getPurchaseOrder(poId));
    }

    @PostMapping("/{poId}/approve")
    public ResponseEntity<PurchaseOrderResponse> approvePO(
            @PathVariable Long poId,
            @RequestBody(required = false) ApprovalRequest request) {
        return ResponseEntity.ok(poService.approvePurchaseOrder(
            poId, currentUserId(), currentUserRole(),
            request != null ? request.getComments() : null));
    }

    @PostMapping("/{poId}/reject")
    public ResponseEntity<PurchaseOrderResponse> rejectPO(
            @PathVariable Long poId,
            @RequestBody(required = false) RejectRequest request) {
        return ResponseEntity.ok(poService.rejectPurchaseOrder(
            poId, currentUserId(), currentUserRole(),
            request != null ? request.getComments() : null));
    }

    @PutMapping("/{poId}/status")
    public ResponseEntity<PurchaseOrderResponse> updateStatus(
            @PathVariable Long poId,
            @RequestParam String status) {
        return ResponseEntity.ok(poService.updateStatus(poId, status, currentUserId()));
    }

    /** Soft-delete alias: cancels the PO (status → Cancelled). */
    @PostMapping("/{poId}/cancel")
    public ResponseEntity<PurchaseOrderResponse> cancelPO(@PathVariable Long poId) {
        return ResponseEntity.ok(poService.updateStatus(poId, "Cancelled", currentUserId()));
    }

    @PutMapping("/{poId}")
    public ResponseEntity<PurchaseOrderResponse> updatePO(
            @PathVariable Long poId,
            @Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.ok(poService.updatePurchaseOrder(poId, request));
    }

    @GetMapping("/{poId}/pdf")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long poId) {
        byte[] pdf = pdfService.generatePdf(poId);
        String filename = "PO-" + String.format("%06d", poId) + ".pdf";
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    @PostMapping("/{poId}/acknowledge")
    public ResponseEntity<PurchaseOrderResponse> acknowledgePO(
            @PathVariable Long poId,
            @RequestBody(required = false) AcknowledgeRequest request) {
        Long userId = currentUserId();
        Long vendorId = resolveVendorId(userId, request);
        return ResponseEntity.ok(poService.acknowledgePurchaseOrder(poId, userId, vendorId));
    }

    private Long resolveVendorId(Long userId, AcknowledgeRequest request) {
        try {
            Map<String, Object> vendor = vendorClient.getVendorByUserId(userId);
            if (vendor != null && vendor.get("vendorId") != null) {
                return ((Number) vendor.get("vendorId")).longValue();
            }
        } catch (Exception e) {
            log.warn("Could not resolve vendorId from JWT for PO acknowledge, userId {}: {}", userId, e.getMessage());
        }
        if (request != null && request.getVendorId() != null) {
            return request.getVendorId();
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Could not resolve vendor for current user; provide vendorId");
    }
}
