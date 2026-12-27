package com.procurement.deliveryinvoiceservice.controller;

import com.procurement.deliveryinvoiceservice.dto.*;
import com.procurement.deliveryinvoiceservice.entity.Delivery;
import com.procurement.deliveryinvoiceservice.entity.DeliveryReturn;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAdjustment;
import com.procurement.deliveryinvoiceservice.entity.InvoiceCorrection;
import com.procurement.deliveryinvoiceservice.entity.InvoicePayment;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAuditEvent;
import com.procurement.deliveryinvoiceservice.entity.PaymentBatch;
import com.procurement.deliveryinvoiceservice.infrastructure.client.VendorClient;
import com.procurement.deliveryinvoiceservice.service.DeliveryInvoiceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeliveryInvoiceController {

    private final DeliveryInvoiceService service;
    private final VendorClient vendorClient;

    /** Reads the authenticated userId from the SecurityContext principal.
     *  Set by JwtAuthenticationFilter after validating the JWT — never from a header. */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) return 0L;
        Object principal = auth.getPrincipal();
        if (principal instanceof Long id) return id;
        try { return Long.parseLong(principal.toString()); } catch (NumberFormatException e) { return 0L; }
    }

    private String currentUserRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return "OFFICER";
        return auth.getAuthorities().stream().findFirst()
            .map(a -> a.getAuthority().replace("ROLE_", ""))
            .orElse("OFFICER");
    }

    // ── Deliveries ──────────────────────────────────────────────────────────

    @PostMapping("/deliveries")
    public ResponseEntity<Delivery> createDelivery(@Valid @RequestBody DeliveryRequest request) {
        return ResponseEntity.ok(service.createDelivery(request));
    }

    @GetMapping("/deliveries/{deliveryId}")
    public ResponseEntity<Delivery> getDelivery(@PathVariable Long deliveryId) {
        return ResponseEntity.ok(service.getDeliveryById(deliveryId));
    }

    @PostMapping("/deliveries/{deliveryId}/returns")
    public ResponseEntity<DeliveryReturn> requestDeliveryReturn(@PathVariable Long deliveryId,
            @Valid @RequestBody DeliveryReturnRequest request) {
        return ResponseEntity.ok(service.requestReturn(deliveryId, request, currentUserId()));
    }

    @GetMapping("/deliveries/{deliveryId}/returns")
    public ResponseEntity<List<DeliveryReturn>> getDeliveryReturns(@PathVariable Long deliveryId) {
        return ResponseEntity.ok(service.getReturns(deliveryId));
    }

    @PostMapping("/returns/{returnId}/transition")
    public ResponseEntity<DeliveryReturn> transitionReturn(@PathVariable Long returnId,
            @Valid @RequestBody DeliveryReturnStatusRequest request) {
        return ResponseEntity.ok(service.transitionReturn(returnId, request, currentUserId()));
    }

    @GetMapping("/deliveries/po/{poId}")
    public ResponseEntity<List<Delivery>> getDeliveriesByPO(@PathVariable Long poId) {
        return ResponseEntity.ok(service.getDeliveriesByPO(poId));
    }

    @PutMapping("/deliveries/{deliveryId}/status")
    public ResponseEntity<Delivery> updateDeliveryStatus(
            @PathVariable Long deliveryId,
            @RequestParam String status) {
        return ResponseEntity.ok(service.updateDeliveryStatus(deliveryId, status));
    }

    @GetMapping("/deliveries")
    public ResponseEntity<PagedResponse<Delivery>> getAllDeliveries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String statuses,
            @RequestParam(required = false, defaultValue = "id-desc") String sort) {
        return ResponseEntity.ok(service.getAllDeliveries(page, size, search, status, statuses, sort));
    }

    // ── Invoices ─────────────────────────────────────────────────────────────

    @PostMapping("/invoices")
    public ResponseEntity<Invoice> submitInvoice(@Valid @RequestBody InvoiceRequest request) {
        Long vendorId = request.getVendorId();
        // For vendor roles, always derive vendorId from the authenticated user's profile
        if (isVendorRole()) {
            Long userId = currentUserId();
            try {
                Map<String, Object> profile = vendorClient.getVendorByUserId(userId);
                if (profile != null && profile.get("vendorId") != null) {
                    vendorId = ((Number) profile.get("vendorId")).longValue();
                    request.setVendorId(vendorId);
                }
            } catch (Exception e) {
                log.warn("Could not resolve vendorId from JWT for invoice submission, userId {}: {}", userId, e.getMessage());
            }
        }
        return ResponseEntity.ok(service.submitInvoice(request));
    }

    private boolean isVendorRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().startsWith("ROLE_VENDOR_"));
    }

    @GetMapping("/invoices/{invoiceId}")
    public ResponseEntity<Invoice> getInvoice(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(service.getInvoiceById(invoiceId));
    }

    @PostMapping("/invoices/{invoiceId}/adjustments")
    public ResponseEntity<InvoiceAdjustment> createAdjustment(@PathVariable Long invoiceId, @Valid @RequestBody InvoiceAdjustmentRequest request) {
        return ResponseEntity.ok(service.createAdjustment(invoiceId, request, currentUserId()));
    }

    @GetMapping("/invoices/{invoiceId}/adjustments")
    public ResponseEntity<List<InvoiceAdjustment>> getAdjustments(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(service.getAdjustments(invoiceId));
    }

    @PostMapping("/invoices/{invoiceId}/adjustments/{adjustmentId}/approve")
    public ResponseEntity<InvoiceAdjustment> approveAdjustment(
            @PathVariable Long invoiceId, @PathVariable Long adjustmentId) {
        return ResponseEntity.ok(service.approveAdjustment(invoiceId, adjustmentId, currentUserId()));
    }

    @PostMapping("/invoices/{invoiceId}/adjustments/{adjustmentId}/reject")
    public ResponseEntity<InvoiceAdjustment> rejectAdjustment(
            @PathVariable Long invoiceId, @PathVariable Long adjustmentId) {
        return ResponseEntity.ok(service.rejectAdjustment(invoiceId, adjustmentId, currentUserId()));
    }

    @PostMapping("/invoices/{invoiceId}/corrections")
    public ResponseEntity<InvoiceCorrection> submitCorrection(
            @PathVariable Long invoiceId, @Valid @RequestBody InvoiceCorrectionRequest request) {
        return ResponseEntity.ok(service.submitCorrection(invoiceId, request, currentUserId()));
    }

    @GetMapping("/invoices/{invoiceId}/corrections")
    public ResponseEntity<List<InvoiceCorrection>> getCorrections(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(service.getCorrections(invoiceId));
    }

    @PostMapping("/invoices/{invoiceId}/payment-hold")
    public ResponseEntity<Invoice> placePaymentHold(@PathVariable Long invoiceId, @Valid @RequestBody PaymentHoldRequest request) {
        return ResponseEntity.ok(service.setPaymentHold(invoiceId, request, currentUserId(), true));
    }

    @DeleteMapping("/invoices/{invoiceId}/payment-hold")
    public ResponseEntity<Invoice> releasePaymentHold(@PathVariable Long invoiceId) {
        PaymentHoldRequest request = new PaymentHoldRequest(); request.setReason("released");
        return ResponseEntity.ok(service.setPaymentHold(invoiceId, request, currentUserId(), false));
    }

    @GetMapping("/invoices/{invoiceId}/audit")
    public ResponseEntity<List<InvoiceAuditEvent>> getInvoiceAudit(@PathVariable Long invoiceId) {
        service.getInvoiceById(invoiceId); // confirms existence and applies tenant access before reading history
        return ResponseEntity.ok(service.getInvoiceAuditHistory(invoiceId));
    }

    @GetMapping("/invoices/approval-queue")
    public ResponseEntity<List<Invoice>> getApprovalQueue(
            @RequestParam(required = false) Boolean overdueOnly) {
        return ResponseEntity.ok(service.getApprovalQueue(overdueOnly));
    }

    @PostMapping("/invoices/{invoiceId}/assign-approval")
    public ResponseEntity<Invoice> assignApproval(
            @PathVariable Long invoiceId, @Valid @RequestBody ApprovalAssignmentRequest request) {
        return ResponseEntity.ok(service.assignApproval(invoiceId, request, currentUserId()));
    }

    @PostMapping("/invoices/{invoiceId}/approve")
    public ResponseEntity<Invoice> approveInvoice(
            @PathVariable Long invoiceId, @Valid @RequestBody ApprovalDecisionRequest request) {
        return ResponseEntity.ok(service.approveInvoice(invoiceId, request, currentUserId()));
    }

    @PostMapping("/invoices/{invoiceId}/reject")
    public ResponseEntity<Invoice> rejectInvoice(
            @PathVariable Long invoiceId, @Valid @RequestBody ApprovalDecisionRequest request) {
        return ResponseEntity.ok(service.rejectInvoice(invoiceId, request, currentUserId()));
    }

    @PostMapping("/payment-batches")
    public ResponseEntity<PaymentBatch> createPaymentBatch(@Valid @RequestBody CreatePaymentBatchRequest request) {
        return ResponseEntity.ok(service.createPaymentBatch(request, currentUserId()));
    }

    @GetMapping("/payment-batches")
    public ResponseEntity<List<PaymentBatch>> getPaymentBatches(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.getPaymentBatches(status));
    }

    @PostMapping("/payment-batches/{batchId}/approve")
    public ResponseEntity<PaymentBatch> approvePaymentBatch(@PathVariable Long batchId) {
        return ResponseEntity.ok(service.approvePaymentBatch(batchId, currentUserId()));
    }

    @PostMapping("/payment-batches/{batchId}/execute")
    public ResponseEntity<PaymentBatch> executePaymentBatch(@PathVariable Long batchId) {
        return ResponseEntity.ok(service.executePaymentBatch(batchId, currentUserId()));
    }

    @GetMapping("/invoices/po/{poId}")
    public ResponseEntity<List<Invoice>> getInvoicesByPO(@PathVariable Long poId) {
        return ResponseEntity.ok(service.getInvoicesByPO(poId));
    }

    @GetMapping("/invoices")
    public ResponseEntity<PagedResponse<Invoice>> getAllInvoices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String statuses,
            @RequestParam(required = false) Long vendorId,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false, defaultValue = "id-desc") String sort) {
        return ResponseEntity.ok(service.getAllInvoices(
            page, size, search, status, statuses, vendorId, sort, overdue));
    }

    @GetMapping("/invoices/vendor/{vendorId}")
    public ResponseEntity<List<Invoice>> getInvoicesByVendor(@PathVariable Long vendorId) {
        return ResponseEntity.ok(service.getInvoicesByVendor(vendorId));
    }

    @PostMapping("/invoices/{invoiceId}/payments")
    public ResponseEntity<InvoicePayment> recordPayment(
            @PathVariable Long invoiceId,
            @Valid @RequestBody RecordPaymentRequest request) {
        return ResponseEntity.ok(service.recordPayment(invoiceId, request, currentUserId()));
    }

    @GetMapping("/invoices/{invoiceId}/payments")
    public ResponseEntity<List<InvoicePayment>> listPayments(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(service.getPaymentsForInvoice(invoiceId));
    }

    @PostMapping("/invoices/{invoiceId}/validate")
    public ResponseEntity<Invoice> validateInvoice(
            @PathVariable Long invoiceId,
            @RequestParam BigDecimal expectedAmount,
            @RequestParam Integer expectedQuantity) {
        return ResponseEntity.ok(service.validateInvoice(invoiceId, expectedAmount, expectedQuantity));
    }

    @PostMapping("/invoices/{invoiceId}/dispute")
    public ResponseEntity<Invoice> disputeInvoice(
            @PathVariable Long invoiceId,
            @RequestParam String reason,
            @RequestParam(required = false) List<Long> evidenceDocumentIds) {
        return ResponseEntity.ok(service.disputeInvoice(invoiceId, reason, evidenceDocumentIds, currentUserId(), currentUserRole()));
    }

    @PostMapping("/invoices/{invoiceId}/mark-paid")
    public ResponseEntity<Invoice> markInvoicePaid(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(service.markInvoicePaid(invoiceId, currentUserId()));
    }

    // ── 3-Way Match ──────────────────────────────────────────────────────────

    @PostMapping("/threewaymatch/validate")
    public ResponseEntity<ThreeWayMatchResponse> performThreeWayMatch(
            @Valid @RequestBody ThreeWayMatchRequest request) {
        return ResponseEntity.ok(service.performThreeWayMatch(
                request.getPoId(),
                request.getDeliveryId(),
                request.getInvoiceId(),
                request.getPoAmount(),
                request.getPoQuantity()));
    }

    @GetMapping("/threewaymatch/po/{poId}")
    public ResponseEntity<ThreeWayMatchResponse> getThreeWayMatch(@PathVariable Long poId) {
        return ResponseEntity.ok(service.getThreeWayMatch(poId));
    }

    // ── Disputes ─────────────────────────────────────────────────────────────

    @PostMapping("/disputes")
    public ResponseEntity<DisputeResponse> raiseDispute(@Valid @RequestBody DisputeRequest request) {
        // userId and role come from the SecurityContext — validated JWT, not a header
        return ResponseEntity.ok(service.raiseDispute(request, currentUserId(), currentUserRole()));
    }

    @GetMapping("/disputes")
    public ResponseEntity<PagedResponse<DisputeResponse>> getAllDisputes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(service.getAllDisputes(page, size));
    }

    @GetMapping("/disputes/{disputeId}")
    public ResponseEntity<DisputeResponse> getDispute(@PathVariable Long disputeId) {
        return ResponseEntity.ok(service.getDisputeById(disputeId));
    }

    @GetMapping("/disputes/status/{status}")
    public ResponseEntity<List<DisputeResponse>> getDisputesByStatus(@PathVariable String status) {
        return ResponseEntity.ok(service.getDisputesByStatus(status));
    }

    @PostMapping("/disputes/{disputeId}/resolve")
    public ResponseEntity<DisputeResponse> resolveDispute(
            @PathVariable Long disputeId,
            @Valid @RequestBody ResolutionRequest request) {
        return ResponseEntity.ok(service.resolveDispute(disputeId, request, currentUserId()));
    }
}
