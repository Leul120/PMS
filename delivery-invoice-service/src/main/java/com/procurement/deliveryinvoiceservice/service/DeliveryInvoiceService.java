package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.*;
import com.procurement.deliveryinvoiceservice.entity.Delivery;
import com.procurement.deliveryinvoiceservice.entity.DeliveryReturn;
import com.procurement.deliveryinvoiceservice.entity.DeliveryLine;
import com.procurement.deliveryinvoiceservice.entity.Dispute;
import com.procurement.deliveryinvoiceservice.entity.Invoice;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAdjustment;
import com.procurement.deliveryinvoiceservice.entity.InvoiceLine;
import com.procurement.deliveryinvoiceservice.entity.InvoiceCorrection;
import com.procurement.deliveryinvoiceservice.entity.InvoicePayment;
import com.procurement.deliveryinvoiceservice.entity.PaymentBatch;
import com.procurement.deliveryinvoiceservice.entity.PaymentBatchItem;
import com.procurement.deliveryinvoiceservice.entity.ThreeWayMatch;
import com.procurement.deliveryinvoiceservice.event.DeliveryCompletedEvent;
import com.procurement.deliveryinvoiceservice.event.DeliveryLineEvent;
import com.procurement.deliveryinvoiceservice.event.InvoiceDiscrepancyEvent;
import com.procurement.deliveryinvoiceservice.event.InvoicePaidEvent;
import com.procurement.deliveryinvoiceservice.event.InvoicePaymentRecordedEvent;
import com.procurement.deliveryinvoiceservice.infrastructure.client.ProcurementClient;
import com.procurement.deliveryinvoiceservice.workflow.AdjustmentStatus;
import com.procurement.deliveryinvoiceservice.workflow.InvoiceStatus;
import com.procurement.deliveryinvoiceservice.repository.DeliveryRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliveryReturnRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliveryLineRepository;
import com.procurement.deliveryinvoiceservice.repository.DeliverySpecifications;
import com.procurement.deliveryinvoiceservice.repository.DisputeRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoicePaymentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceLineRepository;
import com.procurement.deliveryinvoiceservice.repository.PaymentBatchRepository;
import com.procurement.deliveryinvoiceservice.repository.PaymentBatchItemRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceCorrectionRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceAdjustmentRepository;
import com.procurement.deliveryinvoiceservice.repository.InvoiceSpecifications;
import com.procurement.deliveryinvoiceservice.repository.ThreeWayMatchRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeliveryInvoiceService {
    
    private final DeliveryRepository deliveryRepository;
    private final DeliveryReturnRepository deliveryReturnRepository;
    private final DeliveryLineRepository deliveryLineRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceAdjustmentRepository invoiceAdjustmentRepository;
    private final InvoiceCorrectionRepository invoiceCorrectionRepository;
    private final InvoicePaymentRepository invoicePaymentRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    private final InvoiceAuditService invoiceAuditService;
    private final PaymentBatchRepository paymentBatchRepository;
    private final PaymentBatchItemRepository paymentBatchItemRepository;
    private final ThreeWayMatchRepository threeWayMatchRepository;
    private final DisputeRepository disputeRepository;
    private final OutboxService outboxService;
    private final ProcurementClient procurementClient;
    private final MatchToleranceService matchToleranceService;
    private final InvoiceControlService invoiceControlService;
    private final InvoiceDocumentService invoiceDocumentService;
    
    @Transactional
    public Delivery createDelivery(DeliveryRequest request) {
        Long poId = request.getPoId();
        Long vendorId = request.getVendorId();
        LocalDate expectedDate = request.getExpectedDate();
        LocalDate actualDate = request.getActualDate();
        Integer quantityDelivered = request.getQuantityDelivered();
        assertVendorMatchesPurchaseOrder(poId, vendorId);

        Delivery delivery = new Delivery();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }
        delivery.setTenantId(tenantId);
        delivery.setPoId(poId);
        delivery.setExpectedDate(expectedDate);
        delivery.setActualDate(actualDate);
        delivery.setQuantityDelivered(quantityDelivered);
        delivery.setQuantityOrdered(request.getQuantityOrdered());
        delivery.setGrnNumber(request.getGrnNumber() != null && !request.getGrnNumber().isBlank()
            ? request.getGrnNumber().trim().toUpperCase(java.util.Locale.ROOT) : null);
        // A planned receipt must not trigger inventory, scoring, or invoice approval.
        delivery.setDeliveryStatus(actualDate == null ? "Pending" : "Delivered");
        delivery.setIssueNotes(request.getIssueNotes());
        delivery.setQualityRemarks(request.getQualityRemarks());
        delivery.setQualityRating(normaliseQualityRating(request.getQualityRating()));
        delivery.setQualityIssueTypes(normaliseIssueTypes(request.getQualityIssueTypes()));

        int delayDays = 0;
        int expectedDays = 30;
        if (actualDate != null && expectedDate != null && actualDate.isAfter(expectedDate)) {
            delayDays = (int) ChronoUnit.DAYS.between(expectedDate, actualDate);
        }
        delivery.setDelayDays(delayDays);
        if (actualDate != null) {
            delivery.setReceivedAt(LocalDateTime.now());
        }

        Delivery savedDelivery = deliveryRepository.save(delivery);

        if (request.getLines() != null && !request.getLines().isEmpty()) {
            savedDelivery.setLines(buildDeliveryLines(request.getLines(), savedDelivery, tenantId));
            savedDelivery = deliveryRepository.save(savedDelivery);
        }

        if ("Delivered".equals(savedDelivery.getDeliveryStatus())) {
            syncPoOnDelivery(savedDelivery, vendorId, delayDays, expectedDays);
        }
        return savedDelivery;
    }

    private List<DeliveryLine> buildDeliveryLines(List<DeliveryLineRequest> lineRequests, Delivery delivery, Long tenantId) {
        List<DeliveryLine> lines = new ArrayList<>();
        for (DeliveryLineRequest lineReq : lineRequests) {
            DeliveryLine line = new DeliveryLine();
            line.setTenantId(tenantId);
            line.setDelivery(delivery);
            line.setPoLineId(lineReq.getPoLineId());
            line.setItemCode(lineReq.getItemCode());
            line.setItemName(lineReq.getItemName());
            line.setQuantityOrdered(lineReq.getQuantityOrdered());
            line.setQuantityDelivered(lineReq.getQuantityDelivered());
            line.setUnit(lineReq.getUnit());
            line.setLotNumber(lineReq.getLotNumber());
            line.setLocationId(lineReq.getLocationId());
            line.setAcceptanceStatus(lineReq.getAcceptanceStatus() != null
                ? lineReq.getAcceptanceStatus().trim().toUpperCase(java.util.Locale.ROOT) : null);
            line.setQuantityAccepted(lineReq.getQuantityAccepted());
            line.setQuantityRejected(lineReq.getQuantityRejected());
            line.setRejectionReason(lineReq.getRejectionReason());
            line.setSerialNumbers(lineReq.getSerialNumbers());
            line.setExpiryDate(lineReq.getExpiryDate());
            lines.add(line);
        }
        return lines;
    }

    @Transactional
    public DeliveryReturn requestReturn(Long deliveryId, DeliveryReturnRequest request, Long requestedBy) {
        Delivery delivery = getDeliveryById(deliveryId);
        DeliveryLine line = deliveryLineRepository.findById(request.getDeliveryLineId())
            .orElseThrow(() -> new RuntimeException("Delivery line not found: " + request.getDeliveryLineId()));
        if (line.getDelivery() == null || !deliveryId.equals(line.getDelivery().getDeliveryId())) {
            throw new RuntimeException("Return line does not belong to this delivery");
        }
        int delivered = line.getQuantityDelivered() != null ? line.getQuantityDelivered() : 0;
        if (request.getQuantity() > delivered) {
            throw new RuntimeException("Return quantity exceeds delivered quantity");
        }
        DeliveryReturn result = new DeliveryReturn();
        result.setTenantId(delivery.getTenantId());
        result.setDeliveryId(deliveryId);
        result.setDeliveryLineId(line.getDeliveryLineId());
        result.setQuantity(request.getQuantity());
        result.setStatus("REQUESTED");
        result.setReason(request.getReason().trim());
        result.setRmaNumber(request.getRmaNumber());
        result.setReplacementReference(request.getReplacementReference());
        result.setRequestedBy(requestedBy);
        result.setRequestedAt(LocalDateTime.now());
        DeliveryReturn saved = deliveryReturnRepository.save(result);
        outboxService.enqueue("delivery.return.requested", String.valueOf(saved.getReturnId()), java.util.Map.of(
            "tenantId", saved.getTenantId(), "returnId", saved.getReturnId(), "deliveryId", deliveryId,
            "poId", delivery.getPoId(), "deliveryLineId", line.getDeliveryLineId(), "quantity", saved.getQuantity(),
            "reason", saved.getReason()));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<DeliveryReturn> getReturns(Long deliveryId) {
        getDeliveryById(deliveryId);
        return deliveryReturnRepository.findByDeliveryIdOrderByRequestedAtDesc(deliveryId);
    }

    @Transactional
    public DeliveryReturn transitionReturn(Long returnId, DeliveryReturnStatusRequest request, Long actorId) {
        DeliveryReturn returned = deliveryReturnRepository.findById(returnId)
            .orElseThrow(() -> new RuntimeException("Delivery return not found: " + returnId));
        String action = request.getAction().trim().toUpperCase(java.util.Locale.ROOT);
        LocalDateTime now = LocalDateTime.now();
        switch (action) {
            case "AUTHORIZE" -> {
                if (!"REQUESTED".equals(returned.getStatus())) throw new RuntimeException("Only requested returns can be authorized");
                returned.setStatus("AUTHORIZED"); returned.setAuthorizedBy(actorId); returned.setAuthorizedAt(now);
            }
            case "SHIP" -> {
                if (!"AUTHORIZED".equals(returned.getStatus())) throw new RuntimeException("Only authorized returns can be shipped");
                returned.setStatus("SHIPPED"); returned.setShippedAt(now);
            }
            case "CONFIRM_VENDOR_RECEIPT" -> {
                if (!"SHIPPED".equals(returned.getStatus())) throw new RuntimeException("Only shipped returns can be confirmed by the vendor");
                returned.setStatus("RECEIVED_BY_VENDOR"); returned.setVendorReceivedAt(now);
            }
            case "CANCEL" -> {
                if ("RECEIVED_BY_VENDOR".equals(returned.getStatus())) throw new RuntimeException("Completed returns cannot be cancelled");
                returned.setStatus("CANCELLED");
            }
            default -> throw new RuntimeException("Invalid return action");
        }
        DeliveryReturn saved = deliveryReturnRepository.save(returned);
        outboxService.enqueue("delivery.return.updated", String.valueOf(saved.getReturnId()), java.util.Map.of(
            "tenantId", saved.getTenantId(), "returnId", saved.getReturnId(), "deliveryId", saved.getDeliveryId(),
            "status", saved.getStatus(), "actorId", actorId));
        return saved;
    }

    private static String normaliseQualityRating(String rating) {
        if (rating == null || rating.isBlank()) {
            return null;
        }
        return rating.trim().toUpperCase();
    }

    private static String normaliseIssueTypes(String issues) {
        if (issues == null || issues.isBlank()) {
            return null;
        }
        return java.util.Arrays.stream(issues.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(s -> s.toUpperCase())
            .distinct()
            .collect(Collectors.joining(","));
    }

    private void syncPoOnDelivery(Delivery delivery, Long vendorId, int delayDays, int expectedDays) {
        Long poId = delivery.getPoId();
        Long deliveryId = delivery.getDeliveryId();
        Long tenantId = delivery.getTenantId();

        try {
            // Receipt progress + status (Partially Received / Delivered) is applied
            // by procurement-service via delivery.completed Kafka — avoid hardcoding Delivered here.
            log.info("Delivery {} completed for PO {}; receipt sync via Kafka", deliveryId, poId);
        } catch (Exception ex) {
            log.warn("Could not log delivery sync for PO {}: {}", poId, ex.getMessage());
        }

        List<DeliveryLineEvent> lineEvents = delivery.getLines() != null ? delivery.getLines().stream()
            .map(line -> DeliveryLineEvent.builder()
                .poLineId(line.getPoLineId())
                .itemCode(line.getItemCode())
                .itemName(line.getItemName())
                .quantityOrdered(line.getQuantityOrdered())
                .quantityDelivered(line.getQuantityDelivered())
                .unit(line.getUnit())
                .lotNumber(line.getLotNumber())
                .locationId(line.getLocationId())
                .acceptanceStatus(line.getAcceptanceStatus())
                .quantityAccepted(line.getQuantityAccepted())
                .quantityRejected(line.getQuantityRejected())
                .serialNumbers(line.getSerialNumbers())
                .expiryDate(line.getExpiryDate())
                .build())
            .collect(Collectors.toList()) : List.of();

        DeliveryCompletedEvent event = DeliveryCompletedEvent.builder()
            .tenantId(tenantId)
            .deliveryId(deliveryId)
            .poId(poId)
            .vendorId(vendorId)
            .delayDays(delayDays)
            .expectedDays(expectedDays)
            .quantityDelivered(delivery.getQuantityDelivered())
            .quantityOrdered(delivery.getQuantityOrdered())
            .qualityRemarks(delivery.getQualityRemarks())
            .qualityRating(delivery.getQualityRating())
            .qualityIssueTypes(delivery.getQualityIssueTypes())
            .completedAt(LocalDateTime.now())
            .lines(lineEvents)
            .build();

        outboxService.enqueue("delivery.completed", String.valueOf(deliveryId), event);
        log.info("Delivery completed event enqueued: {} for PO: {}", deliveryId, poId);
    }
    
    @Transactional(readOnly = true)
    public List<Delivery> getDeliveriesByPO(Long poId) {
        return deliveryRepository.findByPoId(poId);
    }

    @Transactional(readOnly = true)
    public PagedResponse<Delivery> getAllDeliveries(
            int page,
            int size,
            String search,
            String status,
            String statuses,
            String sort) {
        Specification<Delivery> spec = DeliverySpecifications.combine(search, status, statuses);
        Page<Delivery> p = deliveryRepository.findAll(
            spec, PageRequest.of(page, size, resolveDeliverySort(sort)));
        return PagedResponse.<Delivery>builder()
            .content(p.getContent()).page(p.getNumber()).size(p.getSize())
            .totalElements(p.getTotalElements()).totalPages(p.getTotalPages()).last(p.isLast()).build();
    }

    private Sort resolveDeliverySort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "deliveryId");
        }
        return switch (sort) {
            case "date-asc" -> Sort.by(Sort.Direction.ASC, "expectedDate");
            case "date-desc" -> Sort.by(Sort.Direction.DESC, "expectedDate");
            case "id-asc" -> Sort.by(Sort.Direction.ASC, "deliveryId");
            default -> Sort.by(Sort.Direction.DESC, "deliveryId");
        };
    }
    
    @Transactional
    public Invoice submitInvoice(InvoiceRequest request) {
        Invoice invoice = new Invoice();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }
        invoice.setTenantId(tenantId);
        invoice.setPoId(request.getPoId());
        invoice.setVendorId(request.getVendorId());
        Map<String, Object> purchaseOrder =
            assertVendorMatchesPurchaseOrder(request.getPoId(), request.getVendorId());
        invoice.setInvoiceAmount(request.getInvoiceAmount());
        invoice.setStatus(InvoiceStatus.PENDING);
        invoice.setInvoiceDate(LocalDate.now());
        invoice.setDiscrepancyFlag(false);
        invoice.setAmountPaid(BigDecimal.ZERO);
        if (request.getVendorInvoiceNumber() != null && !request.getVendorInvoiceNumber().isBlank()) {
            String vendorInvoiceNumber = request.getVendorInvoiceNumber().trim().toUpperCase(java.util.Locale.ROOT);
            if (invoiceRepository.existsByTenantIdAndVendorIdAndVendorInvoiceNumber(
                    tenantId, request.getVendorId(), vendorInvoiceNumber)) {
                throw new RuntimeException("Duplicate invoice number for this vendor: " + vendorInvoiceNumber);
            }
            invoice.setVendorInvoiceNumber(vendorInvoiceNumber);
        }
        invoice.setDueDate(request.getDueDate());
        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            invoice.setCurrency(request.getCurrency().trim().toUpperCase());
        } else {
            invoice.setCurrency("USD");
        }
        if (request.getDescription() != null && !request.getDescription().isBlank()) {
            invoice.setDescription(request.getDescription().trim());
        }
        if (request.getLines() != null && !request.getLines().isEmpty()) {
            invoice.setLines(buildInvoiceLines(request.getLines(), invoice, tenantId, request.getInvoiceAmount()));
        }
        invoiceControlService.enrichAndEvaluateSubmission(invoice, purchaseOrder, currentActorId());

        Invoice savedInvoice = invoiceRepository.save(invoice);
        invoiceAuditService.record(savedInvoice, "INVOICE_SUBMITTED", null, savedInvoice.getStatus(),
            "PO=" + savedInvoice.getPoId() + ", vendor=" + savedInvoice.getVendorId()
                + ", amount=" + savedInvoice.getInvoiceAmount());
        log.info("Invoice submitted: {} for PO: {}", savedInvoice.getInvoiceId(), request.getPoId());
        return savedInvoice;
    }

    private List<InvoiceLine> buildInvoiceLines(
            List<InvoiceLineRequest> requests, Invoice invoice, Long tenantId, BigDecimal invoiceAmount) {
        BigDecimal total = BigDecimal.ZERO;
        List<InvoiceLine> lines = new ArrayList<>();
        for (InvoiceLineRequest request : requests) {
            BigDecimal calculated = request.getQuantity().multiply(request.getUnitPrice());
            BigDecimal lineAmount = request.getLineAmount() != null ? request.getLineAmount() : calculated;
            if (lineAmount.compareTo(calculated) != 0) {
                throw new RuntimeException("Invoice line amount must equal quantity multiplied by unit price");
            }
            BigDecimal taxAmount = request.getTaxAmount() != null ? request.getTaxAmount() : BigDecimal.ZERO;
            if (taxAmount.signum() < 0) {
                throw new RuntimeException("Invoice line tax amount cannot be negative");
            }
            InvoiceLine line = new InvoiceLine();
            line.setTenantId(tenantId);
            line.setInvoice(invoice);
            line.setPoLineId(request.getPoLineId());
            line.setDeliveryLineId(request.getDeliveryLineId());
            assertDeliveryLineBelongsToPurchaseOrder(request.getDeliveryLineId(), invoice.getPoId(), request.getPoLineId());
            line.setItemCode(request.getItemCode().trim());
            line.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
            line.setQuantity(request.getQuantity());
            line.setUnitPrice(request.getUnitPrice());
            line.setLineAmount(lineAmount);
            line.setTaxAmount(taxAmount);
            lines.add(line);
            total = total.add(lineAmount).add(taxAmount);
        }
        if (total.compareTo(invoiceAmount) != 0) {
            throw new RuntimeException("Invoice amount must equal the sum of its lines and taxes");
        }
        return lines;
    }

    /**
     * A supplier must only bill against its own PO. Procurement is the system
     * of record, so an unavailable or unknown PO is deliberately rejected
     * instead of accepting an invoice that cannot be controlled or matched.
     */
    private Map<String, Object> assertVendorMatchesPurchaseOrder(Long poId, Long vendorId) {
        Map<String, Object> purchaseOrder = procurementClient.getPurchaseOrderById(poId);
        if (purchaseOrder == null || purchaseOrder.isEmpty()) {
            throw new RuntimeException("Purchase order not found or cannot be verified: " + poId);
        }
        Object poVendorId = purchaseOrder.get("vendorId");
        if (poVendorId == null) {
            throw new RuntimeException("Purchase order has no vendor and cannot be invoiced: " + poId);
        }
        if (!vendorId.equals(Long.valueOf(poVendorId.toString()))) {
            throw new RuntimeException("Invoice vendor does not match the purchase order vendor");
        }
        return purchaseOrder;
    }

    private void assertDeliveryLineBelongsToPurchaseOrder(Long deliveryLineId, Long poId, Long poLineId) {
        if (deliveryLineId == null) {
            return;
        }
        DeliveryLine deliveryLine = deliveryLineRepository.findById(deliveryLineId)
            .orElseThrow(() -> new RuntimeException("Delivery line not found: " + deliveryLineId));
        if (deliveryLine.getDelivery() == null || !poId.equals(deliveryLine.getDelivery().getPoId())) {
            throw new RuntimeException("Invoice line delivery receipt does not belong to the purchase order");
        }
        if (poLineId != null && !poLineId.equals(deliveryLine.getPoLineId())) {
            throw new RuntimeException("Invoice line purchase-order line does not match its delivery receipt line");
        }
    }

    /** @deprecated Prefer {@link #submitInvoice(InvoiceRequest)} */
    @Transactional
    public Invoice submitInvoice(Long poId, BigDecimal invoiceAmount, Long vendorId) {
        InvoiceRequest req = new InvoiceRequest();
        req.setPoId(poId);
        req.setInvoiceAmount(invoiceAmount);
        req.setVendorId(vendorId);
        return submitInvoice(req);
    }

    @Transactional(readOnly = true)
    public Invoice getInvoiceById(Long invoiceId) {
        return invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
    }

    @Transactional
    public InvoiceAdjustment createAdjustment(Long invoiceId, InvoiceAdjustmentRequest request, Long userId) {
        Invoice invoice = getInvoiceById(invoiceId);
        if (!InvoiceStatus.APPROVED.equals(invoice.getStatus()) && !InvoiceStatus.PARTIALLY_PAID.equals(invoice.getStatus())) {
            throw new RuntimeException("Adjustments can only be applied to approved invoices");
        }
        String type = request.getType().trim().toUpperCase(java.util.Locale.ROOT);
        if (!"CREDIT".equals(type) && !"DEBIT".equals(type)) {
            throw new RuntimeException("Adjustment type must be CREDIT or DEBIT");
        }
        if ("CREDIT".equals(type) && request.getAmount().compareTo(invoice.getOpenBalance()) > 0) {
            throw new RuntimeException("Credit note cannot exceed the invoice open balance");
        }
        invoiceDocumentService.validateAdjustmentDocument(invoiceId, request.getDocumentId(), type);

        InvoiceAdjustment adjustment = new InvoiceAdjustment();
        adjustment.setTenantId(invoice.getTenantId());
        adjustment.setInvoiceId(invoiceId);
        adjustment.setType(type);
        adjustment.setAmount(request.getAmount());
        adjustment.setReference(request.getReference().trim());
        adjustment.setReason(request.getReason().trim());
        adjustment.setStatus(AdjustmentStatus.PENDING);
        adjustment.setDocumentId(request.getDocumentId());
        adjustment.setCreatedBy(userId);
        adjustment.setCreatedAt(LocalDateTime.now());
        InvoiceAdjustment saved = invoiceAdjustmentRepository.save(adjustment);
        invoiceAuditService.record(invoice, "INVOICE_" + type + "_NOTE_PENDING", invoice.getStatus(), invoice.getStatus(),
            "reference=" + saved.getReference() + ", amount=" + saved.getAmount() + ", reason=" + saved.getReason());
        return saved;
    }

    @Transactional
    public InvoiceAdjustment approveAdjustment(Long invoiceId, Long adjustmentId, Long userId) {
        Invoice invoice = getInvoiceById(invoiceId);
        InvoiceAdjustment adjustment = invoiceAdjustmentRepository.findById(adjustmentId)
            .orElseThrow(() -> new RuntimeException("Adjustment not found: " + adjustmentId));
        if (!adjustment.getInvoiceId().equals(invoiceId)) {
            throw new RuntimeException("Adjustment not found: " + adjustmentId);
        }
        if (!AdjustmentStatus.PENDING.equals(adjustment.getStatus())) {
            throw new RuntimeException("Only pending adjustments can be approved");
        }
        String type = adjustment.getType();
        BigDecimal signed = "CREDIT".equals(type) ? adjustment.getAmount().negate() : adjustment.getAmount();
        if ("CREDIT".equals(type) && adjustment.getAmount().compareTo(invoice.getOpenBalance()) > 0) {
            throw new RuntimeException("Credit note cannot exceed the invoice open balance");
        }
        invoice.setAdjustmentBalance(
            (invoice.getAdjustmentBalance() != null ? invoice.getAdjustmentBalance() : BigDecimal.ZERO).add(signed));
        invoiceRepository.save(invoice);

        adjustment.setStatus(AdjustmentStatus.APPLIED);
        adjustment.setResolvedBy(userId);
        adjustment.setResolvedAt(LocalDateTime.now());
        InvoiceAdjustment saved = invoiceAdjustmentRepository.save(adjustment);
        invoiceAuditService.record(invoice, "INVOICE_" + type + "_NOTE_APPLIED", invoice.getStatus(), invoice.getStatus(),
            "adjustmentId=" + adjustmentId + ", reference=" + saved.getReference() + ", amount=" + saved.getAmount());
        return saved;
    }

    @Transactional
    public InvoiceAdjustment rejectAdjustment(Long invoiceId, Long adjustmentId, Long userId) {
        Invoice invoice = getInvoiceById(invoiceId);
        InvoiceAdjustment adjustment = invoiceAdjustmentRepository.findById(adjustmentId)
            .orElseThrow(() -> new RuntimeException("Adjustment not found: " + adjustmentId));
        if (!adjustment.getInvoiceId().equals(invoiceId)) {
            throw new RuntimeException("Adjustment not found: " + adjustmentId);
        }
        if (!AdjustmentStatus.PENDING.equals(adjustment.getStatus())) {
            throw new RuntimeException("Only pending adjustments can be rejected");
        }
        adjustment.setStatus(AdjustmentStatus.REJECTED);
        adjustment.setResolvedBy(userId);
        adjustment.setResolvedAt(LocalDateTime.now());
        InvoiceAdjustment saved = invoiceAdjustmentRepository.save(adjustment);
        invoiceAuditService.record(invoice, "INVOICE_" + adjustment.getType() + "_NOTE_REJECTED", invoice.getStatus(), invoice.getStatus(),
            "adjustmentId=" + adjustmentId + ", reference=" + saved.getReference());
        return saved;
    }

    private void assertNoPendingAdjustments(Long invoiceId) {
        if (invoiceAdjustmentRepository.existsByInvoiceIdAndStatus(invoiceId, AdjustmentStatus.PENDING)) {
            throw new RuntimeException("Resolve pending credit/debit notes before recording payment");
        }
    }

    @Transactional(readOnly = true)
    public List<InvoiceAdjustment> getAdjustments(Long invoiceId) { getInvoiceById(invoiceId); return invoiceAdjustmentRepository.findByInvoiceIdOrderByCreatedAtDesc(invoiceId); }

    @Transactional
    public Invoice setPaymentHold(Long invoiceId, PaymentHoldRequest request, Long userId, boolean hold) {
        Invoice invoice = getInvoiceById(invoiceId);
        if (!InvoiceStatus.APPROVED.equals(invoice.getStatus()) && !InvoiceStatus.PARTIALLY_PAID.equals(invoice.getStatus())) {
            throw new RuntimeException("Payment hold requires an approved invoice");
        }
        invoice.setPaymentHold(hold);
        invoice.setPaymentHoldReason(hold ? request.getReason().trim() : null);
        Invoice saved = invoiceRepository.save(invoice);
        invoiceAuditService.record(saved, hold ? "PAYMENT_HOLD_PLACED" : "PAYMENT_HOLD_RELEASED", saved.getStatus(), saved.getStatus(), hold ? saved.getPaymentHoldReason() : "Released by user " + userId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<com.procurement.deliveryinvoiceservice.entity.InvoiceAuditEvent> getInvoiceAuditHistory(Long invoiceId) {
        return invoiceAuditService.history(invoiceId);
    }

    @Transactional(readOnly = true)
    public Delivery getDeliveryById(Long deliveryId) {
        return deliveryRepository.findById(deliveryId)
            .orElseThrow(() -> new RuntimeException("Delivery not found: " + deliveryId));
    }
    
    @Transactional
    public Invoice validateInvoice(Long invoiceId, BigDecimal expectedAmount, Integer expectedQuantity) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found"));

        Long poId = invoice.getPoId();
        if (poId == null) {
            throw new RuntimeException("Invoice is not linked to a purchase order");
        }

        List<Delivery> deliveries = deliveryRepository.findByPoId(poId);
        Delivery delivery = deliveries.stream()
            .filter(d -> "Delivered".equalsIgnoreCase(d.getDeliveryStatus()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException(
                "Cannot approve invoice: no confirmed delivery found for PO " + poId +
                ". Goods must be received before payment can be authorised."));

        PoTotals totals = resolvePoTotals(poId, expectedAmount, expectedQuantity);
        performThreeWayMatch(
            poId,
            delivery.getDeliveryId(),
            invoiceId,
            totals.amount(),
            totals.quantity());
        return getInvoiceById(invoiceId);
    }
    
    @Transactional
    public Invoice disputeInvoice(Long invoiceId, String reason, List<Long> evidenceDocumentIds,
                                  Long raisedBy, String raisedByRole) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found"));
        if (evidenceDocumentIds != null && !evidenceDocumentIds.isEmpty()) {
            invoiceDocumentService.validateEvidenceDocuments(invoiceId, evidenceDocumentIds);
        }
        String priorStatus = invoice.getStatus();
        InvoiceStatus.validateTransition(priorStatus, InvoiceStatus.DISPUTED);
        invoice.setStatus(InvoiceStatus.DISPUTED);
        invoice.setDiscrepancyFlag(true);
        invoice.setDiscrepancyReason(reason);

        Invoice disputedInvoice = invoiceRepository.save(invoice);
        invoiceAuditService.record(disputedInvoice, "INVOICE_DISPUTED", priorStatus, disputedInvoice.getStatus(), reason);

        Dispute dispute = new Dispute();
        Long tenantId = invoice.getTenantId();
        dispute.setTenantId(tenantId);
        dispute.setPoId(invoice.getPoId());
        dispute.setInvoiceId(invoiceId);
        dispute.setRaisedBy(raisedBy);
        dispute.setRaisedByRole(raisedByRole);
        dispute.setDisputeType("INVOICE_DISCREPANCY");
        dispute.setDescription(reason);
        dispute.setEvidenceDocumentIds(formatEvidenceIds(evidenceDocumentIds));
        dispute.setStatus("OPEN");
        dispute.setRaisedAt(LocalDateTime.now());
        Dispute savedDispute = disputeRepository.save(dispute);

        InvoiceDiscrepancyEvent event = InvoiceDiscrepancyEvent.builder()
            .tenantId(invoice.getTenantId())
            .invoiceId(invoiceId)
            .poId(invoice.getPoId())
            .invoiceAmount(invoice.getInvoiceAmount())
            .discrepancyReason(reason)
            .detectedAt(LocalDateTime.now())
            .build();

        outboxService.enqueue("invoice.discrepancy", String.valueOf(invoiceId), event);
        outboxService.enqueue("dispute.raised", String.valueOf(savedDispute.getDisputeId()), Map.of(
            "disputeId", savedDispute.getDisputeId(),
            "poId", invoice.getPoId() != null ? invoice.getPoId() : 0L,
            "invoiceId", invoiceId,
            "disputeType", "INVOICE_DISCREPANCY",
            "description", reason,
            "raisedBy", raisedBy != null ? raisedBy : 0L
        ));
        log.info("Invoice disputed: {} - Reason: {} (dispute {})", invoiceId, reason, savedDispute.getDisputeId());

        return disputedInvoice;
    }

    @Transactional
    public InvoiceCorrection submitCorrection(Long invoiceId, InvoiceCorrectionRequest request, Long userId) {
        Invoice invoice = getInvoiceById(invoiceId);
        if (!InvoiceStatus.AWAITING_CORRECTION.equals(invoice.getStatus())) {
            throw new RuntimeException("Corrections can only be submitted when invoice is Awaiting Correction");
        }
        invoiceDocumentService.validateCorrectionDocument(invoiceId, request.getDocumentId());

        BigDecimal previousAmount = invoice.getInvoiceAmount();
        InvoiceCorrection correction = new InvoiceCorrection();
        correction.setTenantId(invoice.getTenantId());
        correction.setInvoiceId(invoiceId);
        correction.setPreviousAmount(previousAmount);
        correction.setCorrectedAmount(request.getCorrectedAmount());
        correction.setVendorInvoiceNumber(
            request.getVendorInvoiceNumber() != null && !request.getVendorInvoiceNumber().isBlank()
                ? request.getVendorInvoiceNumber().trim()
                : invoice.getVendorInvoiceNumber());
        correction.setReason(request.getReason().trim());
        correction.setDocumentId(request.getDocumentId());
        correction.setSubmittedBy(userId);
        correction.setSubmittedAt(LocalDateTime.now());
        InvoiceCorrection saved = invoiceCorrectionRepository.save(correction);

        String priorStatus = invoice.getStatus();
        InvoiceStatus.validateTransition(priorStatus, InvoiceStatus.PENDING);
        invoice.setInvoiceAmount(request.getCorrectedAmount());
        if (request.getVendorInvoiceNumber() != null && !request.getVendorInvoiceNumber().isBlank()) {
            invoice.setVendorInvoiceNumber(request.getVendorInvoiceNumber().trim());
        }
        invoice.setDiscrepancyFlag(false);
        invoice.setDiscrepancyReason(null);
        invoice.setStatus(InvoiceStatus.PENDING);
        invoiceRepository.save(invoice);

        invoiceAuditService.record(invoice, "INVOICE_CORRECTION_SUBMITTED", priorStatus, invoice.getStatus(),
            "correctionId=" + saved.getCorrectionId() + ", previousAmount=" + previousAmount
                + ", correctedAmount=" + request.getCorrectedAmount());

        outboxService.enqueue("invoice.correction.submitted", String.valueOf(saved.getCorrectionId()), Map.of(
            "correctionId", saved.getCorrectionId(),
            "invoiceId", invoiceId,
            "previousAmount", previousAmount,
            "correctedAmount", request.getCorrectedAmount(),
            "submittedBy", userId
        ));

        log.info("Invoice correction submitted: {} for invoice {}", saved.getCorrectionId(), invoiceId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<InvoiceCorrection> getCorrections(Long invoiceId) {
        getInvoiceById(invoiceId);
        return invoiceCorrectionRepository.findByInvoiceIdOrderBySubmittedAtDesc(invoiceId);
    }
    
    @Transactional(readOnly = true)
    public List<Invoice> getInvoicesByPO(Long poId) {
        return invoiceRepository.findByPoId(poId);
    }

    @Transactional(readOnly = true)
    public List<Invoice> getInvoicesByVendor(Long vendorId) {
        return invoiceRepository.findByVendorId(vendorId);
    }

    private static final java.util.Map<String, String> DELIVERY_STATUS_MAP = java.util.Map.of(
        "pending", "Pending",
        "shipped", "Shipped",
        "in_transit", "In Transit",
        "intransit", "In Transit",
        "in transit", "In Transit",
        "delivered", "Delivered",
        "completed", "Delivered",
        "cancelled", "Cancelled",
        "canceled", "Cancelled"
    );

    @Transactional
    public Delivery updateDeliveryStatus(Long deliveryId, String status) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
            .orElseThrow(() -> new RuntimeException("Delivery not found: " + deliveryId));

        String normalised = status == null ? "" : status.trim().toLowerCase();
        String canonical = DELIVERY_STATUS_MAP.get(normalised);
        if (canonical == null) {
            throw new RuntimeException(
                "Invalid delivery status '" + status + "'. Allowed: Pending, Shipped, In Transit, Delivered, Cancelled.");
        }
        delivery.setDeliveryStatus(canonical);
        Delivery updated = deliveryRepository.save(delivery);
        log.info("Delivery {} status updated to: {}", deliveryId, canonical);
        if ("Delivered".equals(canonical)) {
            Long poId = delivery.getPoId();
            Long vendorId = null;
            try {
                Map<String, Object> po = procurementClient.getPurchaseOrderById(poId);
                Object vendorIdObj = po.get("vendorId");
                vendorId = vendorIdObj != null ? Long.parseLong(vendorIdObj.toString()) : null;
            } catch (Exception ex) {
                log.warn("Could not resolve vendor for delivery {}: {}", deliveryId, ex.getMessage());
            }
            syncPoOnDelivery(updated, vendorId,
                delivery.getDelayDays() != null ? delivery.getDelayDays() : 0,
                30);
        }

        return updated;
    }
    
    @Transactional(readOnly = true)
    public PagedResponse<Invoice> getAllInvoices(
            int page,
            int size,
            String search,
            String status,
            String statuses,
            Long vendorId,
            String sort,
            Boolean overdue) {
        Specification<Invoice> spec = InvoiceSpecifications.combine(search, status, statuses, vendorId, overdue);
        Page<Invoice> p = invoiceRepository.findAll(
            spec, PageRequest.of(page, size, resolveInvoiceSort(sort)));
        return PagedResponse.<Invoice>builder()
            .content(p.getContent()).page(p.getNumber()).size(p.getSize())
            .totalElements(p.getTotalElements()).totalPages(p.getTotalPages()).last(p.isLast()).build();
    }

    private Sort resolveInvoiceSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "invoiceId");
        }
        return switch (sort) {
            case "amount-asc" -> Sort.by(Sort.Direction.ASC, "invoiceAmount");
            case "amount-desc" -> Sort.by(Sort.Direction.DESC, "invoiceAmount");
            case "date-asc" -> Sort.by(Sort.Direction.ASC, "invoiceDate");
            case "date-desc" -> Sort.by(Sort.Direction.DESC, "invoiceDate");
            case "id-asc" -> Sort.by(Sort.Direction.ASC, "invoiceId");
            default -> Sort.by(Sort.Direction.DESC, "invoiceId");
        };
    }
    
    @Transactional
    public ThreeWayMatchResponse performThreeWayMatch(Long poId, Long deliveryId, Long invoiceId,
                                                       BigDecimal poAmount, Integer poQuantity) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
            .orElseThrow(() -> new RuntimeException("Delivery not found"));
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found"));

        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }

        PoTotals totals = resolvePoTotals(poId, poAmount, poQuantity);
        BigDecimal effectivePoAmount = totals.amount();
        int effectivePoQuantity = totals.quantity();

        int deliveredQtySum = deliveryRepository.findByPoId(poId).stream()
            .filter(d -> "Delivered".equalsIgnoreCase(d.getDeliveryStatus()))
            .mapToInt(d -> d.getQuantityDelivered() != null ? d.getQuantityDelivered() : 0)
            .sum();
        if (deliveredQtySum <= 0 && delivery.getQuantityDelivered() != null) {
            deliveredQtySum = delivery.getQuantityDelivered();
        }

        var tol = matchToleranceService.getEffective(tenantId);
        BigDecimal qtyTol = tol.getQuantityTolerancePercent();
        BigDecimal priceTol = tol.getPriceTolerancePercent() != null
            ? tol.getPriceTolerancePercent()
            : tol.getAmountTolerancePercent();

        boolean headerQuantityMatch = MatchToleranceService.withinTolerance(
            BigDecimal.valueOf(effectivePoQuantity),
            BigDecimal.valueOf(deliveredQtySum),
            qtyTol);
        boolean priceMatch = MatchToleranceService.withinTolerance(
            effectivePoAmount, invoice.getInvoiceAmount(), priceTol);

        LineReceiptMatch lineReceiptMatch = evaluateLineReceiptMatch(invoice, poId, qtyTol);
        boolean quantityMatch = headerQuantityMatch && lineReceiptMatch.matched();
        
        String status = (quantityMatch && priceMatch) ? "MATCHED" : "MISMATCH";
        String mismatchReason = "";
        if (!headerQuantityMatch) {
            mismatchReason += "Quantity mismatch: PO " + effectivePoQuantity + " vs Delivered total "
                + deliveredQtySum
                + " (tolerance " + qtyTol + "%). ";
        }
        if (!lineReceiptMatch.matched()) {
            mismatchReason += lineReceiptMatch.reason();
        }
        if (!priceMatch) {
            mismatchReason += "Price mismatch: PO " + effectivePoAmount + " vs Invoice "
                + invoice.getInvoiceAmount()
                + " (tolerance " + priceTol + "%)";
        }
        
        ThreeWayMatch match = new ThreeWayMatch();
        match.setTenantId(tenantId);
        match.setPoId(poId);
        match.setDeliveryId(deliveryId);
        match.setInvoiceId(invoiceId);
        match.setPoAmount(effectivePoAmount);
        match.setPoQuantity(effectivePoQuantity);
        match.setInvoiceAmount(invoice.getInvoiceAmount());
        match.setDeliveryQuantity(deliveredQtySum);
        match.setQuantityMatch(quantityMatch);
        match.setPriceMatch(priceMatch);
        match.setStatus(status);
        match.setMismatchReason(mismatchReason.isEmpty() ? null : mismatchReason);
        match.setValidatedAt(LocalDateTime.now());
        
        ThreeWayMatch savedMatch = threeWayMatchRepository.save(match);

        if ("MATCHED".equals(status)) {
            String priorStatus = invoice.getStatus();
            InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.PENDING_APPROVAL);
            invoice.setStatus(InvoiceStatus.PENDING_APPROVAL);
            invoice.setApprovalDueAt(defaultApprovalDueDate());
            invoice.setDiscrepancyFlag(false);
            invoice.setDiscrepancyReason(null);
            invoiceRepository.save(invoice);
            invoiceAuditService.record(invoice, "THREE_WAY_MATCHED_AWAITING_APPROVAL", priorStatus, invoice.getStatus(),
                "PO=" + poId + ", delivery=" + deliveryId + ", match=" + savedMatch.getMatchId()
                    + ", approvalDue=" + invoice.getApprovalDueAt());
            log.info("Invoice {} matched and queued for approval for PO {}", invoiceId, poId);
        } else {
            String priorStatus = invoice.getStatus();
            InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.DISPUTED);
            invoice.setStatus(InvoiceStatus.DISPUTED);
            invoice.setDiscrepancyFlag(true);
            invoice.setDiscrepancyReason(mismatchReason.isEmpty() ? "3-way match mismatch" : mismatchReason);
            invoiceRepository.save(invoice);
            invoiceAuditService.record(invoice, "THREE_WAY_MATCH_EXCEPTION", priorStatus, invoice.getStatus(),
                invoice.getDiscrepancyReason());

            InvoiceDiscrepancyEvent event = InvoiceDiscrepancyEvent.builder()
                .tenantId(tenantId)
                .invoiceId(invoiceId)
                .poId(poId)
                .invoiceAmount(invoice.getInvoiceAmount())
                .expectedAmount(effectivePoAmount)
                .discrepancyReason(invoice.getDiscrepancyReason())
                .detectedAt(LocalDateTime.now())
                .build();
            outboxService.enqueue("invoice.discrepancy", String.valueOf(invoiceId), event);
            log.info("Invoice {} disputed via 3-way match for PO {}", invoiceId, poId);
        }
        
        log.info("3-Way Match performed for PO {}: {}", poId, status);
        return mapToThreeWayMatchResponse(savedMatch);
    }

    /**
     * Prefer PO totals from procurement-service; fall back to client-provided values when unavailable.
     */
    private PoTotals resolvePoTotals(Long poId, BigDecimal clientAmount, Integer clientQuantity) {
        BigDecimal amount = clientAmount;
        Integer quantity = clientQuantity;
        try {
            Map<String, Object> po = procurementClient.getPurchaseOrderById(poId);
            if (po != null && !po.isEmpty()) {
                Object total = po.get("totalAmount");
                if (total == null) total = po.get("amount");
                if (total != null) {
                    amount = new BigDecimal(total.toString());
                }
                Object qty = po.get("orderedQuantity");
                if (qty == null) qty = po.get("expectedQuantity");
                if (qty == null) qty = po.get("quantity");
                if (qty != null) {
                    quantity = Integer.parseInt(qty.toString().split("\\.")[0]);
                }
            }
        } catch (Exception ex) {
            log.warn("Could not load PO {} totals from procurement; using client values: {}", poId, ex.getMessage());
        }
        if (amount == null) {
            throw new RuntimeException("PO amount is required for 3-way match");
        }
        if (quantity == null) {
            quantity = 0;
        }
        return new PoTotals(amount, quantity);
    }

    private record PoTotals(BigDecimal amount, int quantity) {}

    /**
     * Header matching remains available for historical invoices, while invoices
     * that provide billed lines gain receipt-level quantity protection.
     */
    private LineReceiptMatch evaluateLineReceiptMatch(Invoice invoice, Long poId, BigDecimal tolerancePercent) {
        if (invoice.getLines() == null || invoice.getLines().isEmpty()) {
            return new LineReceiptMatch(true, "");
        }
        for (InvoiceLine invoiceLine : invoice.getLines()) {
            if (invoiceLine.getDeliveryLineId() == null) {
                return new LineReceiptMatch(false,
                    "Invoice line " + invoiceLine.getItemCode() + " is not linked to a delivery receipt. ");
            }
            DeliveryLine deliveryLine = deliveryLineRepository.findById(invoiceLine.getDeliveryLineId())
                .orElseThrow(() -> new RuntimeException("Delivery line not found: " + invoiceLine.getDeliveryLineId()));
            if (deliveryLine.getDelivery() == null || !poId.equals(deliveryLine.getDelivery().getPoId())) {
                return new LineReceiptMatch(false,
                    "Invoice line " + invoiceLine.getItemCode() + " is linked to a receipt from another purchase order. ");
            }
            if (!invoiceLine.getItemCode().equalsIgnoreCase(deliveryLine.getItemCode())) {
                return new LineReceiptMatch(false,
                    "Invoice line item " + invoiceLine.getItemCode() + " does not match receipt item "
                        + deliveryLine.getItemCode() + ". ");
            }
            BigDecimal previouslyApproved = invoiceLineRepository.approvedBilledQuantityForDeliveryLine(
                deliveryLine.getDeliveryLineId(), invoice.getInvoiceId());
            if (previouslyApproved == null) {
                previouslyApproved = BigDecimal.ZERO;
            }
            BigDecimal received = BigDecimal.valueOf(
                deliveryLine.getQuantityDelivered() != null ? deliveryLine.getQuantityDelivered() : 0);
            BigDecimal newlyBilled = previouslyApproved.add(invoiceLine.getQuantity());
            if (!MatchToleranceService.withinTolerance(received, newlyBilled, tolerancePercent)
                    && newlyBilled.compareTo(received) > 0) {
                return new LineReceiptMatch(false,
                    "Invoice line " + invoiceLine.getItemCode() + " bills " + newlyBilled
                        + " but only " + received + " was received. ");
            }
        }
        return new LineReceiptMatch(true, "");
    }

    private record LineReceiptMatch(boolean matched, String reason) {}

    @Transactional
    public PaymentBatch createPaymentBatch(CreatePaymentBatchRequest request, Long createdBy) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (request.getScheduledPaymentDate().isBefore(LocalDate.now())) {
            throw new RuntimeException("Scheduled payment date cannot be in the past");
        }
        PaymentBatch batch = new PaymentBatch();
        batch.setTenantId(tenantId);
        batch.setBatchNumber("PB-" + tenantId + "-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        batch.setStatus("DRAFT");
        batch.setScheduledPaymentDate(request.getScheduledPaymentDate());
        batch.setCreatedBy(createdBy);
        batch.setNotes(request.getNotes() != null ? request.getNotes().trim() : null);

        BigDecimal total = BigDecimal.ZERO;
        String currency = null;
        java.util.Set<Long> uniqueInvoiceIds = new java.util.HashSet<>(request.getInvoiceIds());
        if (uniqueInvoiceIds.size() != request.getInvoiceIds().size()) {
            throw new RuntimeException("A payment batch cannot contain the same invoice more than once");
        }
        for (Long invoiceId : uniqueInvoiceIds) {
            Invoice invoice = getInvoiceById(invoiceId);
            if (!InvoiceStatus.canRecordPayment(invoice.getStatus()) || invoice.getOpenBalance().signum() <= 0) {
                throw new RuntimeException("Invoice " + invoiceId + " is not eligible for payment");
            }
            invoiceControlService.assertPostingAllowed(invoice);
            if (paymentBatchItemRepository.existsByInvoiceIdAndBatch_StatusIn(invoiceId, List.of("DRAFT", "APPROVED"))) {
                throw new RuntimeException("Invoice " + invoiceId + " is already in an active payment batch");
            }
            String invoiceCurrency = invoice.getCurrency() == null ? "USD" : invoice.getCurrency();
            if (currency != null && !currency.equals(invoiceCurrency)) {
                throw new RuntimeException("All invoices in a payment batch must use the same currency");
            }
            currency = invoiceCurrency;
            PaymentBatchItem item = new PaymentBatchItem();
            item.setTenantId(tenantId);
            item.setBatch(batch);
            item.setInvoiceId(invoiceId);
            item.setAmount(invoice.getOpenBalance());
            batch.getItems().add(item);
            total = total.add(item.getAmount());
        }
        batch.setCurrency(currency);
        batch.setTotalAmount(total);
        PaymentBatch saved = paymentBatchRepository.save(batch);
        for (PaymentBatchItem item : saved.getItems()) {
            Invoice invoice = getInvoiceById(item.getInvoiceId());
            invoiceAuditService.record(invoice, "PAYMENT_BATCH_CREATED", invoice.getStatus(), invoice.getStatus(),
                "batch=" + saved.getBatchNumber() + ", amount=" + item.getAmount());
        }
        return saved;
    }

    @Transactional
    public PaymentBatch approvePaymentBatch(Long batchId, Long approvedBy) {
        PaymentBatch batch = getPaymentBatch(batchId);
        if (!"DRAFT".equals(batch.getStatus())) {
            throw new RuntimeException("Only draft payment batches can be approved");
        }
        batch.setStatus("APPROVED");
        batch.setApprovedBy(approvedBy);
        batch.setApprovedAt(LocalDateTime.now());
        PaymentBatch saved = paymentBatchRepository.save(batch);
        for (PaymentBatchItem item : saved.getItems()) {
            Invoice invoice = getInvoiceById(item.getInvoiceId());
            invoiceAuditService.record(invoice, "PAYMENT_BATCH_APPROVED", invoice.getStatus(), invoice.getStatus(),
                "batch=" + saved.getBatchNumber() + ", approvedBy=" + approvedBy);
        }
        return saved;
    }

    @Transactional
    public PaymentBatch executePaymentBatch(Long batchId, Long executedBy) {
        PaymentBatch batch = getPaymentBatch(batchId);
        if (!"APPROVED".equals(batch.getStatus())) {
            throw new RuntimeException("Only approved payment batches can be executed");
        }
        if (batch.getScheduledPaymentDate().isAfter(LocalDate.now())) {
            throw new RuntimeException("Payment batch is scheduled for " + batch.getScheduledPaymentDate());
        }
        for (PaymentBatchItem item : batch.getItems()) {
            RecordPaymentRequest request = new RecordPaymentRequest();
            request.setAmount(item.getAmount());
            request.setMethod("WIRE");
            request.setReference(batch.getBatchNumber());
            request.setNotes("Executed from payment batch " + batch.getBatchNumber());
            InvoicePayment payment = recordPayment(item.getInvoiceId(), request, executedBy);
            payment.setPaymentBatchId(batch.getPaymentBatchId());
            invoicePaymentRepository.save(payment);
        }
        batch.setStatus("EXECUTED");
        batch.setExecutedBy(executedBy);
        batch.setExecutedAt(LocalDateTime.now());
        return paymentBatchRepository.save(batch);
    }

    @Transactional(readOnly = true)
    public List<PaymentBatch> getPaymentBatches(String status) {
        if (status == null || status.isBlank()) {
            return paymentBatchRepository.findAll();
        }
        return paymentBatchRepository.findByStatusOrderByScheduledPaymentDateAsc(status.trim().toUpperCase());
    }

    private PaymentBatch getPaymentBatch(Long batchId) {
        return paymentBatchRepository.findById(batchId)
            .orElseThrow(() -> new RuntimeException("Payment batch not found: " + batchId));
    }

    @Transactional
    public Invoice assignApproval(Long invoiceId, ApprovalAssignmentRequest request, Long assignedBy) {
        Invoice invoice = getInvoiceById(invoiceId);
        if (!InvoiceStatus.PENDING_APPROVAL.equals(invoice.getStatus())) {
            throw new RuntimeException("Invoice is not awaiting approval");
        }
        invoice.setAssignedApproverId(request.getApproverId());
        invoice.setApprovalDueAt(request.getDueDate() != null ? request.getDueDate() : defaultApprovalDueDate());
        Invoice saved = invoiceRepository.save(invoice);
        invoiceAuditService.record(saved, "APPROVAL_ASSIGNED", saved.getStatus(), saved.getStatus(),
            "assignedBy=" + assignedBy + ", approver=" + request.getApproverId() + ", due=" + saved.getApprovalDueAt());
        return saved;
    }

    @Transactional
    public Invoice approveInvoice(Long invoiceId, ApprovalDecisionRequest request, Long approverId) {
        Invoice invoice = getInvoiceById(invoiceId);
        assertAssignedApprover(invoice, approverId);
        invoiceControlService.assertApprovalAllowed(invoice, approverId);
        InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.APPROVED);
        String priorStatus = invoice.getStatus();
        invoice.setStatus(InvoiceStatus.APPROVED);
        Invoice saved = invoiceRepository.save(invoice);
        invoiceAuditService.record(saved, "INVOICE_APPROVED", priorStatus, saved.getStatus(), request.getComment());
        return saved;
    }

    @Transactional
    public Invoice rejectInvoice(Long invoiceId, ApprovalDecisionRequest request, Long approverId) {
        Invoice invoice = getInvoiceById(invoiceId);
        assertAssignedApprover(invoice, approverId);
        InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.REJECTED);
        String priorStatus = invoice.getStatus();
        invoice.setStatus(InvoiceStatus.REJECTED);
        invoice.setDiscrepancyFlag(true);
        invoice.setDiscrepancyReason(request.getComment());
        Invoice saved = invoiceRepository.save(invoice);
        invoiceAuditService.record(saved, "INVOICE_REJECTED", priorStatus, saved.getStatus(), request.getComment());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Invoice> getApprovalQueue(Boolean overdueOnly) {
        if (Boolean.TRUE.equals(overdueOnly)) {
            return invoiceRepository.findByStatusAndApprovalDueAtBeforeOrderByApprovalDueAtAsc(
                InvoiceStatus.PENDING_APPROVAL, LocalDate.now());
        }
        return invoiceRepository.findByStatusOrderByApprovalDueAtAsc(InvoiceStatus.PENDING_APPROVAL);
    }

    private void assertAssignedApprover(Invoice invoice, Long approverId) {
        if (!InvoiceStatus.PENDING_APPROVAL.equals(invoice.getStatus())) {
            throw new RuntimeException("Invoice is not awaiting approval");
        }
    }

    private LocalDate defaultApprovalDueDate() {
        LocalDate date = LocalDate.now();
        int businessDays = 0;
        while (businessDays < 3) {
            date = date.plusDays(1);
            if (date.getDayOfWeek() != java.time.DayOfWeek.SATURDAY
                    && date.getDayOfWeek() != java.time.DayOfWeek.SUNDAY) {
                businessDays++;
            }
        }
        return date;
    }

    @Transactional
    public Invoice markInvoicePaid(Long invoiceId, Long markedBy) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found"));
        BigDecimal open = invoice.getOpenBalance();
        if (open.compareTo(BigDecimal.ZERO) <= 0
            && InvoiceStatus.PAID.equals(invoice.getStatus())) {
            return invoice;
        }
        if (open.compareTo(BigDecimal.ZERO) <= 0) {
            InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.PAID);
            invoice.setStatus(InvoiceStatus.PAID);
            if (invoice.getAmountPaid() == null) {
                invoice.setAmountPaid(invoice.getInvoiceAmount() != null ? invoice.getInvoiceAmount() : BigDecimal.ZERO);
            }
            return invoiceRepository.save(invoice);
        }
        RecordPaymentRequest req = new RecordPaymentRequest();
        req.setAmount(open);
        req.setMethod("OTHER");
        req.setReference("PAY-IN-FULL");
        req.setNotes("Marked paid in full");
        recordPayment(invoiceId, req, markedBy);
        return getInvoiceById(invoiceId);
    }

    @Transactional
    public InvoicePayment recordPayment(Long invoiceId, RecordPaymentRequest request, Long recordedBy) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new RuntimeException("Invoice not found"));

        if (!InvoiceStatus.canRecordPayment(invoice.getStatus())) {
            throw new RuntimeException(
                "Cannot record payment on invoice in status " + invoice.getStatus()
                    + ". Invoice must be Approved or Partially Paid.");
        }
        if (Boolean.TRUE.equals(invoice.getPaymentHold())) {
            throw new RuntimeException("Invoice is on payment hold: " + invoice.getPaymentHoldReason());
        }
        assertNoPendingAdjustments(invoiceId);
        invoiceControlService.assertPostingAllowed(invoice);

        BigDecimal amount = request.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Payment amount must be positive");
        }

        BigDecimal open = invoice.getOpenBalance();
        if (amount.compareTo(open) > 0) {
            throw new RuntimeException(
                "Payment amount " + amount + " exceeds open balance " + open);
        }

        String method = normalisePaymentMethod(request.getMethod());
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            tenantId = invoice.getTenantId();
        }

        InvoicePayment payment = new InvoicePayment();
        payment.setTenantId(tenantId);
        payment.setInvoiceId(invoiceId);
        payment.setAmount(amount);
        payment.setPaidAt(LocalDateTime.now());
        payment.setMethod(method);
        payment.setReference(request.getReference() != null ? request.getReference().trim() : null);
        payment.setNotes(request.getNotes() != null ? request.getNotes().trim() : null);
        payment.setRecordedBy(recordedBy);
        InvoicePayment saved = invoicePaymentRepository.save(payment);

        BigDecimal paidSoFar = invoice.getAmountPaid() != null ? invoice.getAmountPaid() : BigDecimal.ZERO;
        BigDecimal newPaid = paidSoFar.add(amount);
        invoice.setAmountPaid(newPaid);

        BigDecimal remaining = (invoice.getInvoiceAmount() != null ? invoice.getInvoiceAmount() : BigDecimal.ZERO)
            .subtract(newPaid);
        boolean fullyPaid = remaining.compareTo(new BigDecimal("0.01")) < 0;
        String nextStatus = fullyPaid ? InvoiceStatus.PAID : InvoiceStatus.PARTIALLY_PAID;
        InvoiceStatus.validateTransition(invoice.getStatus(), nextStatus);
        invoice.setStatus(nextStatus);
        if (fullyPaid) {
            invoice.setAmountPaid(invoice.getInvoiceAmount());
        }
        invoiceRepository.save(invoice);
        invoiceAuditService.record(invoice, "PAYMENT_RECORDED", null, invoice.getStatus(),
            "paymentId=" + saved.getPaymentId() + ", amount=" + amount + ", method=" + method
                + ", reference=" + (saved.getReference() == null ? "" : saved.getReference()));

        InvoicePaymentRecordedEvent recordedEvent = InvoicePaymentRecordedEvent.builder()
            .tenantId(invoice.getTenantId())
            .invoiceId(invoiceId)
            .paymentId(saved.getPaymentId())
            .poId(invoice.getPoId())
            .vendorId(invoice.getVendorId())
            .paymentAmount(amount)
            .invoiceAmount(invoice.getInvoiceAmount())
            .amountPaid(invoice.getAmountPaid())
            .openBalance(invoice.getOpenBalance())
            .method(method)
            .reference(saved.getReference())
            .invoiceStatus(invoice.getStatus())
            .recordedBy(recordedBy)
            .paidAt(saved.getPaidAt())
            .build();
        outboxService.enqueue("invoice.payment.recorded", String.valueOf(saved.getPaymentId()), recordedEvent);

        if (fullyPaid) {
            InvoicePaidEvent paidEvent = InvoicePaidEvent.builder()
                .tenantId(invoice.getTenantId())
                .invoiceId(invoiceId)
                .poId(invoice.getPoId())
                .vendorId(invoice.getVendorId())
                .invoiceAmount(invoice.getInvoiceAmount())
                .markedPaidBy(recordedBy)
                .paidAt(saved.getPaidAt())
                .build();
            outboxService.enqueue("invoice.paid", String.valueOf(invoiceId), paidEvent);
        }

        log.info("Payment {} recorded on invoice {} (status={})", saved.getPaymentId(), invoiceId, invoice.getStatus());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<InvoicePayment> getPaymentsForInvoice(Long invoiceId) {
        if (!invoiceRepository.existsById(invoiceId)) {
            throw new RuntimeException("Invoice not found: " + invoiceId);
        }
        return invoicePaymentRepository.findByInvoiceIdOrderByPaidAtDesc(invoiceId);
    }

    private static String normalisePaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            return "OTHER";
        }
        String m = method.trim().toUpperCase();
        return switch (m) {
            case "WIRE", "CHEQUE", "CHECK", "CARD", "OTHER" -> "CHECK".equals(m) ? "CHEQUE" : m;
            default -> "OTHER";
        };
    }

    private Long currentActorId() {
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
    
    @Transactional(readOnly = true)
    public ThreeWayMatchResponse getThreeWayMatch(Long poId) {
        ThreeWayMatch match = threeWayMatchRepository.findByPoId(poId)
            .orElseThrow(() -> new RuntimeException("3-Way Match not found for PO: " + poId));
        return mapToThreeWayMatchResponse(match);
    }
    
    @Transactional
    public DisputeResponse raiseDispute(DisputeRequest request, Long raisedBy, String raisedByRole) {
        Dispute dispute = new Dispute();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }
        if (request.getInvoiceId() != null && request.getEvidenceDocumentIds() != null
                && !request.getEvidenceDocumentIds().isEmpty()) {
            invoiceDocumentService.validateEvidenceDocuments(request.getInvoiceId(), request.getEvidenceDocumentIds());
        }
        dispute.setTenantId(tenantId);
        dispute.setPoId(request.getPoId());
        dispute.setDeliveryId(request.getDeliveryId());
        dispute.setInvoiceId(request.getInvoiceId());
        dispute.setRaisedBy(raisedBy);
        dispute.setRaisedByRole(raisedByRole);
        dispute.setDisputeType(request.getDisputeType());
        dispute.setDescription(request.getDescription());
        dispute.setEvidenceDocumentIds(formatEvidenceIds(request.getEvidenceDocumentIds()));
        dispute.setStatus("OPEN");
        dispute.setRaisedAt(LocalDateTime.now());

        Dispute savedDispute = disputeRepository.save(dispute);

        outboxService.enqueue("dispute.raised", String.valueOf(savedDispute.getDisputeId()), Map.of(
            "disputeId", savedDispute.getDisputeId(),
            "poId", request.getPoId(),
            "disputeType", request.getDisputeType(),
            "description", request.getDescription(),
            "raisedBy", raisedBy,
            "raisedByRole", raisedByRole != null ? raisedByRole : ""
        ));

        log.info("Dispute raised: {} for PO: {}", savedDispute.getDisputeId(), request.getPoId());
        return mapToDisputeResponse(savedDispute);
    }
    
    @Transactional
    public DisputeResponse resolveDispute(Long disputeId, ResolutionRequest request, Long resolvedBy) {
        Dispute dispute = disputeRepository.findById(disputeId)
            .orElseThrow(() -> new RuntimeException("Dispute not found"));
        
        dispute.setStatus("RESOLVED");
        dispute.setResolution(request.getResolution());
        dispute.setResolvedBy(resolvedBy);
        dispute.setResolvedAt(LocalDateTime.now());
        
        Dispute resolvedDispute = disputeRepository.save(dispute);

        // Update linked invoice status based on resolution outcome
        if (resolvedDispute.getInvoiceId() != null) {
            invoiceRepository.findById(resolvedDispute.getInvoiceId()).ifPresent(invoice -> {
                if (InvoiceStatus.DISPUTED.equals(invoice.getStatus())) {
                    String outcome = request.getOutcome() != null ? request.getOutcome().trim().toUpperCase() : "";
                    if ("REJECT_INVOICE".equals(outcome) || "REQUEST_CORRECTION".equals(outcome)) {
                        assertDisputeEvidence(resolvedDispute, invoice.getInvoiceId());
                    }
                    if ("APPROVE_INVOICE".equals(outcome)) {
                        String priorStatus = invoice.getStatus();
                        InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.APPROVED);
                        invoice.setStatus(InvoiceStatus.APPROVED);
                        invoice.setDiscrepancyFlag(false);
                        invoiceAuditService.record(invoice, "DISPUTE_RESOLVED_APPROVED", priorStatus, invoice.getStatus(),
                            "disputeId=" + disputeId + ", resolution=" + request.getResolution());
                    } else if ("REJECT_INVOICE".equals(outcome)) {
                        String priorStatus = invoice.getStatus();
                        InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.REJECTED);
                        invoice.setStatus(InvoiceStatus.REJECTED);
                        invoiceAuditService.record(invoice, "DISPUTE_RESOLVED_REJECTED", priorStatus, invoice.getStatus(),
                            "disputeId=" + disputeId + ", resolution=" + request.getResolution());
                    } else if ("REQUEST_CORRECTION".equals(outcome)) {
                        String priorStatus = invoice.getStatus();
                        InvoiceStatus.validateTransition(invoice.getStatus(), InvoiceStatus.AWAITING_CORRECTION);
                        invoice.setStatus(InvoiceStatus.AWAITING_CORRECTION);
                        invoice.setDiscrepancyFlag(true);
                        invoiceAuditService.record(invoice, "DISPUTE_REQUEST_CORRECTION", priorStatus, invoice.getStatus(),
                            "disputeId=" + disputeId + ", resolution=" + request.getResolution());
                    } else {
                        throw new RuntimeException(
                            "Invalid dispute outcome. Use APPROVE_INVOICE, REJECT_INVOICE, or REQUEST_CORRECTION");
                    }
                    invoiceRepository.save(invoice);
                    log.info("Invoice {} status updated to {} after dispute {} resolution",
                        invoice.getInvoiceId(), invoice.getStatus(), disputeId);
                }
            });
        }

        outboxService.enqueue("dispute.resolved", String.valueOf(disputeId), Map.of(
            "disputeId", disputeId,
            "poId", resolvedDispute.getPoId() != null ? resolvedDispute.getPoId() : 0L,
            "resolution", request.getResolution() != null ? request.getResolution() : "",
            "resolvedBy", resolvedBy,
            "disputeType", resolvedDispute.getDisputeType() != null ? resolvedDispute.getDisputeType() : ""
        ));

        log.info("Dispute resolved: {}", disputeId);
        return mapToDisputeResponse(resolvedDispute);
    }
    
    @Transactional(readOnly = true)
    public PagedResponse<DisputeResponse> getAllDisputes(int page, int size) {
        Page<Dispute> p = disputeRepository.findAll(
            PageRequest.of(page, size, Sort.unsorted()));
        return PagedResponse.<DisputeResponse>builder()
            .content(p.getContent().stream().map(this::mapToDisputeResponse).collect(Collectors.toList()))
            .page(p.getNumber()).size(p.getSize())
            .totalElements(p.getTotalElements()).totalPages(p.getTotalPages()).last(p.isLast()).build();
    }
    
    @Transactional(readOnly = true)
    public List<DisputeResponse> getDisputesByStatus(String status) {
        return disputeRepository.findByStatus(status).stream()
            .map(this::mapToDisputeResponse)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DisputeResponse getDisputeById(Long disputeId) {
        Dispute dispute = disputeRepository.findById(disputeId)
            .orElseThrow(() -> new RuntimeException("Dispute not found: " + disputeId));
        return mapToDisputeResponse(dispute);
    }
    
    private ThreeWayMatchResponse mapToThreeWayMatchResponse(ThreeWayMatch match) {
        return ThreeWayMatchResponse.builder()
            .matchId(match.getMatchId())
            .poId(match.getPoId())
            .deliveryId(match.getDeliveryId())
            .invoiceId(match.getInvoiceId())
            .poAmount(match.getPoAmount())
            .poQuantity(match.getPoQuantity())
            .invoiceAmount(match.getInvoiceAmount())
            .deliveryQuantity(match.getDeliveryQuantity())
            .quantityMatch(match.getQuantityMatch())
            .priceMatch(match.getPriceMatch())
            .status(match.getStatus())
            .mismatchReason(match.getMismatchReason())
            .validatedAt(match.getValidatedAt())
            .build();
    }
    
    private DisputeResponse mapToDisputeResponse(Dispute dispute) {
        return DisputeResponse.builder()
            .disputeId(dispute.getDisputeId())
            .poId(dispute.getPoId())
            .deliveryId(dispute.getDeliveryId())
            .invoiceId(dispute.getInvoiceId())
            .raisedBy(dispute.getRaisedBy())
            .raisedByRole(dispute.getRaisedByRole())
            .disputeType(dispute.getDisputeType())
            .description(dispute.getDescription())
            .status(dispute.getStatus())
            .resolution(dispute.getResolution())
            .resolvedBy(dispute.getResolvedBy())
            .raisedAt(dispute.getRaisedAt())
            .resolvedAt(dispute.getResolvedAt())
            .evidenceDocumentIds(dispute.getEvidenceDocumentIds())
            .build();
    }

    private void assertDisputeEvidence(Dispute dispute, Long invoiceId) {
        boolean hasDisputeEvidence = dispute.getEvidenceDocumentIds() != null
            && !dispute.getEvidenceDocumentIds().isBlank();
        long invoiceEvidenceCount = invoiceDocumentService.countByType(invoiceId, "DISPUTE_EVIDENCE");
        if (!hasDisputeEvidence && invoiceEvidenceCount <= 0) {
            throw new RuntimeException(
                "Dispute evidence is required for reject or correction outcomes. "
                    + "Upload DISPUTE_EVIDENCE documents on the invoice first.");
        }
    }

    private static String formatEvidenceIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return null;
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
