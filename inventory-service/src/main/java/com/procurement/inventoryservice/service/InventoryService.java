package com.procurement.inventoryservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.inventoryservice.dto.*;
import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.PendingAdjustment;
import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import com.procurement.inventoryservice.event.*;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.InventorySpecifications;
import com.procurement.inventoryservice.repository.PendingAdjustmentRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.core.ParameterizedTypeReference;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final MovementService movementService;
    private final ReservationService reservationService;
    private final InventoryConfigService configService;
    private final LotSerialService lotSerialService;
    private final UomConversionService uomConversionService;
    private final KitBomService kitBomService;
    private final StockPositionService stockPositionService;
    private final PurchaseSupplyService purchaseSupplyService;
    private final ReplenishmentService replenishmentService;
    private final EventInboxService eventInboxService;
    private final OutboxService outboxService;
    private final PendingAdjustmentRepository pendingAdjustmentRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${PROCUREMENT_SERVICE_URL:http://procurement-service:8084}")
    private String procurementServiceUrl;

    @Transactional(readOnly = true)
    public PagedResponse<InventoryItem> getAllItems(
            int page, int size, String search, String category, String location,
            InventoryStockStatus stockStatus, String sort) {
        Specification<InventoryItem> spec = InventorySpecifications.combine(
            search, category, location, stockStatus);
        Page<InventoryItem> p = inventoryRepository.findAll(
            spec, PageRequest.of(page, size, resolveSort(sort)));
        Long tenantId = TenantContext.requireCurrentTenant();
        List<InventoryItem> content = p.getContent();
        for (InventoryItem item : content) {
            enrichProjected(tenantId, item);
        }
        return PagedResponse.<InventoryItem>builder()
            .content(content).page(p.getNumber()).size(p.getSize())
            .totalElements(p.getTotalElements()).totalPages(p.getTotalPages()).last(p.isLast()).build();
    }

    @Transactional(readOnly = true)
    public InventoryStatsResponse getStats() {
        Object[] row = unwrapAggregateRow(inventoryRepository.aggregateStats());
        return InventoryStatsResponse.builder()
            .productCount(asLong(row, 0))
            .totalUnits(asLong(row, 1))
            .outOfStock(asLong(row, 2))
            .lowStock(asLong(row, 3))
            .inStock(asLong(row, 4))
            .overMax(asLong(row, 5))
            .build();
    }

    /** Spring Data may wrap a multi-column projection as Object[]{ Object[]{...} }. */
    private static Object[] unwrapAggregateRow(Object[] raw) {
        if (raw == null || raw.length == 0) return new Object[6];
        if (raw.length == 1 && raw[0] instanceof Object[] nested) return nested;
        return raw;
    }

    private static long asLong(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) return 0L;
        if (row[index] instanceof Number n) return n.longValue();
        return 0L;
    }

    @Transactional(readOnly = true)
    public InventoryFilterOptionsResponse getFilterOptions() {
        return InventoryFilterOptionsResponse.builder()
            .categories(inventoryRepository.findDistinctCategories())
            .locations(inventoryRepository.findDistinctLocations())
            .build();
    }

    private Sort resolveSort(String sort) {
        if (sort == null || sort.isBlank()) return Sort.by(Sort.Direction.ASC, "name");
        return switch (sort) {
            case "name-desc" -> Sort.by(Sort.Direction.DESC, "name");
            case "qty-asc" -> Sort.by(Sort.Direction.ASC, "quantity");
            case "qty-desc" -> Sort.by(Sort.Direction.DESC, "quantity");
            case "sku-asc" -> Sort.by(Sort.Direction.ASC, "itemCode");
            case "updated-desc" -> Sort.by(Sort.Direction.DESC, "updatedAt");
            default -> Sort.by(Sort.Direction.ASC, "name");
        };
    }

    @Transactional(readOnly = true)
    public InventoryItem getItemById(Long id) {
        InventoryItem item = inventoryRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Item not found: " + id));
        enrichProjected(TenantContext.requireCurrentTenant(), item);
        return item;
    }

    private void enrichProjected(Long tenantId, InventoryItem item) {
        int onOrder = purchaseSupplyService.onOrderQty(tenantId, item.getItemCode());
        item.setOnOrderQuantity(onOrder);
        item.setProjectedAvailable(item.getAvailable() + onOrder);
    }

    @Transactional
    public InventoryItem createItem(InventoryItemRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (request.getQuantity() == null) {
            throw new InventoryException("Quantity is required when creating an item");
        }
        if (inventoryRepository.findByTenantIdAndItemCode(tenantId, request.getItemCode()).isPresent()) {
            throw new InventoryException("Item code already exists: " + request.getItemCode());
        }
        String barcode = normalizeBarcode(request.getBarcode());
        if (barcode != null && inventoryRepository.findByTenantIdAndBarcode(tenantId, barcode).isPresent()) {
            throw new InventoryException("Barcode already exists: " + barcode);
        }
        InventoryItem item = new InventoryItem();
        item.setTenantId(tenantId);
        item.setItemCode(request.getItemCode().trim());
        item.setBarcode(barcode);
        item.setName(request.getName());
        item.setDescription(request.getDescription());
        item.setQuantity(request.getQuantity());
        item.setReservedQuantity(0);
        item.setMinStock(request.getMinStock());
        item.setMaxStock(request.getMaxStock());
        item.setReorderPoint(request.getReorderPoint());
        item.setReorderQuantity(request.getReorderQuantity());
        item.setUnit(request.getUnit());
        item.setLocation(request.getLocation());
        item.setCategory(request.getCategory());
        item.setLocationId(request.getLocationId());
        item.setItemType(request.getItemType() != null ? request.getItemType() : "STOCK");
        item.setTrackingMode(request.getTrackingMode() != null ? request.getTrackingMode() : "NONE");
        item.setAttributesJson(request.getAttributesJson());
        item.setBaseUom(request.getBaseUom() != null ? request.getBaseUom() : request.getUnit());
        item = inventoryRepository.save(item);
        stockPositionService.ensurePositionFromItem(item);
        return item;
    }

    @Transactional
    public InventoryItem updateItem(Long id, InventoryItemRequest request) {
        InventoryItem item = getItemById(id);
        Long tenantId = item.getTenantId();
        item.setName(request.getName());
        item.setDescription(request.getDescription());
        item.setMinStock(request.getMinStock());
        item.setMaxStock(request.getMaxStock());
        if (request.getReorderPoint() != null) item.setReorderPoint(request.getReorderPoint());
        if (request.getReorderQuantity() != null) item.setReorderQuantity(request.getReorderQuantity());
        item.setUnit(request.getUnit());
        item.setLocation(request.getLocation());
        item.setCategory(request.getCategory());
        if (request.getLocationId() != null) item.setLocationId(request.getLocationId());
        if (request.getItemType() != null) item.setItemType(request.getItemType());
        if (request.getTrackingMode() != null) item.setTrackingMode(request.getTrackingMode());
        if (request.getAttributesJson() != null) item.setAttributesJson(request.getAttributesJson());
        if (request.getBaseUom() != null) item.setBaseUom(request.getBaseUom());
        if (request.getBarcode() != null) {
            String barcode = normalizeBarcode(request.getBarcode());
            if (barcode != null) {
                inventoryRepository.findByTenantIdAndBarcode(tenantId, barcode)
                    .filter(other -> !other.getId().equals(item.getId()))
                    .ifPresent(other -> {
                        throw new InventoryException("Barcode already exists: " + barcode);
                    });
            }
            item.setBarcode(barcode);
        }
        // Quantity changes only via adjust / movements
        return inventoryRepository.save(item);
    }

    private String normalizeBarcode(String barcode) {
        if (barcode == null) return null;
        String trimmed = barcode.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Transactional
    public void deleteItem(Long id) {
        inventoryRepository.delete(getItemById(id));
    }

    @Transactional
    public InventoryItem adjustStock(Long id, AdjustStockRequest request) {
        return adjustStock(id, request, null);
    }

    /**
     * Adjusts stock directly if auto-approved or user is the required approver.
     * Otherwise creates a pending adjustment and returns null to signal the caller.
     */
    @Transactional
    public InventoryItem adjustStock(Long id, AdjustStockRequest request, String authHeader) {
        InventoryItem item = getItemById(id);
        if (request.getQuantityChange() == null) {
            throw new RuntimeException("quantityChange is required");
        }

        AdjustmentApprovalResult approval = resolveAdjustmentApproval(request.getQuantityChange(), authHeader);

        if (approval.needsPending) {
            PendingAdjustment pa = new PendingAdjustment();
            pa.setTenantId(TenantContext.requireCurrentTenant());
            pa.setInventoryItemId(item.getId());
            pa.setItemCode(item.getItemCode());
            pa.setItemName(item.getName());
            pa.setQuantityChange(request.getQuantityChange());
            pa.setReasonCode(request.getReasonCode());
            pa.setNotes(request.getNotes());
            pa.setLocationId(request.getLocationId());
            pa.setStatus("PENDING");
            pa.setApprovalMode(approval.approvalMode != null ? approval.approvalMode : "TIER");
            pa.setCurrentApprovalLevel(approval.currentLevel != null ? approval.currentLevel : 1);
            pa.setRequiredMaxLevel(approval.maxLevel != null ? approval.maxLevel : 1);
            pa.setRequiredApproverRole(approval.requiredRole);
            pa.setRequestedByUserId(extractUserId());
            pa.setRequestedByRole(approval.userRole);
            pendingAdjustmentRepository.save(pa);
            log.info("Created pending adjustment {} for item {} qty={} mode={} level={}/{} requiredRole={}",
                pa.getId(), item.getItemCode(), request.getQuantityChange(),
                pa.getApprovalMode(), pa.getCurrentApprovalLevel(), pa.getRequiredMaxLevel(),
                approval.requiredRole);
            throw new InventoryException("PENDING_APPROVAL:" + pa.getId()
                + ":Adjustment queued for " + approval.requiredRole + " approval.");
        }

        movementService.adjust(item, request.getQuantityChange(), request.getReasonCode(),
            request.getNotes(),
            request.getLocationId() != null ? request.getLocationId() : item.getLocationId(),
            null, ReferenceType.MANUAL.name(), null, null, null);
        checkLowStockAlert(item);
        return item;
    }

    /** Back-compat for callers that still send a bare quantityChange map. */
    @Transactional
    public InventoryItem adjustStock(Long id, Integer quantityChange) {
        AdjustStockRequest req = new AdjustStockRequest();
        req.setQuantityChange(quantityChange);
        return adjustStock(id, req);
    }

    private static class AdjustmentApprovalResult {
        boolean needsPending;
        String requiredRole;
        String userRole;
        String approvalMode;
        Integer currentLevel;
        Integer maxLevel;
    }

    private AdjustmentApprovalResult resolveAdjustmentApproval(Integer quantityChange, String authHeader) {
        AdjustmentApprovalResult result = new AdjustmentApprovalResult();
        result.needsPending = false;

        if (authHeader == null || authHeader.isBlank()) return result;
        if (quantityChange == null || quantityChange == 0) return result;

        String userRole = extractUserRole();
        result.userRole = userRole;
        if (userRole.isBlank()) return result;

        // Role-name bypasses removed — approval follows the tenant workflow only
        // (SUPER_ADMIN may still resolve pending items via PendingAdjustmentService).

        BigDecimal impact = BigDecimal.valueOf(Math.abs(quantityChange));

        Map<String, Object> ctx;
        try {
            WebClient webClient = WebClient.builder()
                .baseUrl(procurementServiceUrl)
                .build();

            ctx = webClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/api/procurement/workflows/context")
                    .queryParam("entityType", "INVENTORY_ADJUSTMENT")
                    .queryParam("amount", impact)
                    .queryParam("currentLevel", 1)
                    .build()
                )
                .header("Authorization", authHeader)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        } catch (Exception e) {
            throw new InventoryException("Failed to resolve inventory adjustment approval workflow: " + e.getMessage());
        }

        if (ctx == null) return result;

        boolean autoApproved = Boolean.TRUE.equals(ctx.get("autoApproved"));
        String requiredApproverRole = (String) ctx.get("requiredApproverRole");
        String mode = ctx.get("approvalMode") != null ? ctx.get("approvalMode").toString() : "TIER";
        int maxLevel = ctx.get("requiredMaxLevel") instanceof Number n ? n.intValue() : 1;

        result.approvalMode = mode;
        result.currentLevel = 1;
        result.maxLevel = maxLevel;
        result.requiredRole = requiredApproverRole;

        if (autoApproved) return result;

        boolean sequential = "SEQUENTIAL".equalsIgnoreCase(mode);
        boolean matchesRole = requiredApproverRole != null && requiredApproverRole.equalsIgnoreCase(userRole);

        // TIER (or single-step sequential): matching role can apply immediately
        if (!sequential && matchesRole) return result;
        if (sequential && maxLevel <= 1 && matchesRole) return result;

        // Multi-step sequential or wrong role → queue for approval
        result.needsPending = true;
        return result;
    }

    private String extractUserRole() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) return "";
        return auth.getAuthorities().stream()
            .findFirst()
            .map(a -> a.getAuthority().replace("ROLE_", ""))
            .orElse("");
    }

    private Long extractUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Long l) return l;
        return null;
    }

    @Transactional
    public InventoryItem receiveStock(ManualReceiptRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findByTenantIdAndItemCode(tenantId, request.getItemCode().trim())
            .orElseThrow(() -> new RuntimeException("Item not found: " + request.getItemCode()));
        String refType = request.getReferenceType() != null ? request.getReferenceType() : ReferenceType.MANUAL.name();
        int baseQty = uomConversionService.toBaseQuantity(item, request.getQuantity(), request.getUom());
        movementService.receive(item, baseQty, request.getReasonCode(), request.getNotes(),
            request.getLocationId(), userId, refType, request.getReferenceId(),
            request.getLotNumber(), null, request.getUnitCost());
        lotSerialService.recordReceipt(item, baseQty, request.getLocationId(),
            request.getLotNumber(), request.getSerialNumbers(), request.getExpiryDate(),
            refType, request.getReferenceId());
        checkLowStockAlert(item);
        return item;
    }

    @Transactional
    public InventoryItem issueStock(IssueStockRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findByTenantIdAndItemCode(tenantId, request.getItemCode().trim())
            .orElseThrow(() -> new RuntimeException("Item not found: " + request.getItemCode()));
        String refType = request.getReferenceType() != null ? request.getReferenceType() : ReferenceType.MANUAL.name();
        int baseQty = uomConversionService.toBaseQuantity(item, request.getQuantity(), request.getUom());
        // explodeKit=true → virtual kit: issue BOM components only
        // default/false → issue finished kit on-hand (after assemble)
        boolean explode = Boolean.TRUE.equals(request.getExplodeKit());
        if (explode) {
            boolean applied = kitBomService.explodeOnIssue(
                item, baseQty, request.getLocationId(), userId, refType, request.getReferenceId());
            if (!applied) {
                throw new RuntimeException("Cannot explode kit " + item.getItemCode() + " — no BOM defined");
            }
        } else {
            movementService.issue(item, baseQty, request.getReasonCode(), request.getNotes(),
                request.getLocationId(), userId, refType, request.getReferenceId(),
                request.getLotNumber(), request.getSerialNumbers());
        }
        checkLowStockAlert(item);
        return item;
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> getLowStockItems() {
        return inventoryRepository.findLowStockItems();
    }

    @Scheduled(fixedRateString = "${inventory.low-stock-check-ms:3600000}")
    @Transactional
    public void scheduledLowStockCheck() {
        List<InventoryItem> lowItems = inventoryRepository.findLowStockItems();
        if (lowItems.isEmpty()) return;
        log.info("Low stock check: {} item(s) need attention", lowItems.size());
        for (InventoryItem item : lowItems) {
            try {
                if (item.getTenantId() != null) {
                    TenantContext.setCurrentTenant(item.getTenantId());
                }
                publishLowStock(item);
            } catch (Exception e) {
                log.warn("Failed to publish low-stock event for {}: {}", item.getItemCode(), e.getMessage());
            } finally {
                TenantContext.clear();
            }
        }
    }

    @Scheduled(fixedRateString = "${inventory.expiry-hold-check-ms:3600000}")
    @Transactional
    public void scheduledExpiryHolds() {
        try {
            int n = lotSerialService.applyExpiryHolds(null);
            if (n > 0) log.info("Expiry hold job marked {} lot(s) as EXPIRED", n);
        } catch (Exception e) {
            log.warn("Expiry hold job failed: {}", e.getMessage());
        }
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 2000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE)
    @KafkaListener(topics = "po.approved", groupId = "inventory-service-group")
    @Transactional
    public void handlePOApproved(Map<String, Object> event) {
        PoApprovedListenerDTO dto = objectMapper.convertValue(event, PoApprovedListenerDTO.class);
        Long tenantId = dto.getTenantId();
        Long poId = dto.getPoId();
        log.info("PO approved event received: poId={}, tenantId={}, lines={}",
            poId, tenantId, dto.getLines() != null ? dto.getLines().size() : 0);
        if (tenantId == null || poId == null) {
            log.warn("po.approved missing tenantId/poId — ignoring");
            return;
        }
        TenantContext.setCurrentTenant(tenantId);
        try {
            String eventKey = EventInboxService.key("po.approved", poId);
            if (!eventInboxService.tryBegin(tenantId, "po.approved", eventKey, "PO", poId)) {
                return;
            }
            TenantInventoryConfig config = configService.getOrCreate(tenantId);

            // Preferred path: expected inbound supply (does not reduce available)
            if (config.isTrackPurchaseSupplyOnPoApproval()) {
                purchaseSupplyService.upsertFromPoApproved(tenantId, poId, dto.getVendorId(), dto.getLines());
            }

            if (dto.getRequisitionId() != null) {
                int linked = replenishmentService.linkPoByRequisition(tenantId, dto.getRequisitionId(), poId);
                if (linked > 0) {
                    log.info("Linked {} replenishment suggestion(s) to PO {} via requisition {}",
                        linked, poId, dto.getRequisitionId());
                }
            }

            // Legacy opt-in: reserve on-hand against PO (reduces available) — off by default
            if (config.isAutoReserveOnPoApproval()) {
                if (!configService.isModuleEnabled(tenantId, ModuleGuard.RESERVATIONS)) {
                    log.info("RESERVATIONS module disabled for tenant {} — skipping PO reserve", tenantId);
                } else {
                    reservationService.reserveForPo(tenantId, poId, dto.getLines());
                }
            }
        } finally {
            TenantContext.clear();
        }
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 2000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE)
    @KafkaListener(topics = "delivery.completed", groupId = "inventory-service-group")
    @Transactional
    public void handleDeliveryCompleted(Map<String, Object> event) {
        DeliveryCompletedListenerDTO dto = objectMapper.convertValue(event, DeliveryCompletedListenerDTO.class);
        Long tenantId = dto.getTenantId();
        Long deliveryId = dto.getDeliveryId();
        Long poId = dto.getPoId();
        log.info("Delivery completed: deliveryId={}, poId={}, lines={}",
            deliveryId, poId, dto.getLines() != null ? dto.getLines().size() : 0);
        if (tenantId == null || deliveryId == null) {
            log.warn("delivery.completed missing tenantId/deliveryId — ignoring");
            return;
        }
        TenantContext.setCurrentTenant(tenantId);
        try {
            String eventKey = EventInboxService.key("delivery.completed", deliveryId);
            if (!eventInboxService.tryBegin(tenantId, "delivery.completed", eventKey, "DELIVERY", deliveryId)) {
                return;
            }
            TenantInventoryConfig config = configService.getOrCreate(tenantId);
            if (!config.isAutoReceiveOnDelivery()) {
                log.info("autoReceiveOnDelivery disabled for tenant {} — skipping", tenantId);
                return;
            }
            if (dto.getLines() == null || dto.getLines().isEmpty()) {
                log.warn("delivery.completed for delivery {} has no lines — cannot auto-receive", deliveryId);
                return;
            }
            List<InventoryReceivedLineEvent> receivedLines = new ArrayList<>();
            for (DeliveryCompletedLineListenerDTO line : dto.getLines()) {
                if (line.getItemCode() == null || line.getItemCode().isBlank()) continue;
                int qty = line.getQuantityDelivered() != null ? line.getQuantityDelivered() : 0;
                if (qty <= 0) continue;
                InventoryItem item = inventoryRepository
                    .findByTenantIdAndItemCode(tenantId, line.getItemCode().trim())
                    .orElse(null);
                if (item == null) {
                    log.warn("Cannot receive delivery {}: item {} not found", deliveryId, line.getItemCode());
                    continue;
                }
                Long locationId = line.getLocationId() != null ? line.getLocationId()
                    : (config.getDefaultLocationId() != null ? config.getDefaultLocationId() : item.getLocationId());

                java.math.BigDecimal unitCost = purchaseSupplyService.applyDeliveryReceipt(
                    tenantId, poId, line.getItemCode().trim(), qty, locationId);

                movementService.receive(item, qty, null, "Auto-receive from delivery " + deliveryId,
                    locationId, null, ReferenceType.DELIVERY.name(), deliveryId, line.getLotNumber(), null,
                    unitCost);
                lotSerialService.recordReceipt(item, qty, locationId, line.getLotNumber(), null,
                    ReferenceType.DELIVERY.name(), deliveryId);

                // Only release on-hand reservation if legacy auto-reserve was used
                if (config.isAutoReserveOnPoApproval()) {
                    reservationService.fulfillOnReceive(tenantId, poId, line.getItemCode().trim(), qty);
                }
                checkLowStockAlert(item);
                receivedLines.add(InventoryReceivedLineEvent.builder()
                    .itemCode(line.getItemCode()).quantity(qty).build());
            }
            if (!receivedLines.isEmpty()) {
                outboxService.enqueue("inventory.received", String.valueOf(deliveryId),
                    InventoryReceivedEvent.builder()
                        .tenantId(tenantId).deliveryId(deliveryId).poId(poId).lines(receivedLines).build());
            }
        } finally {
            TenantContext.clear();
        }
    }

    @DltHandler
    public void handleDlt(Map<String, Object> event,
                          org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record) {
        log.error("Inventory DLT: exhausted retries. Topic={}, Event={}", record.topic(), event);
    }

    void checkLowStockAlert(InventoryItem item) {
        if (item.getAvailable() <= item.getMinStock()) {
            try {
                publishLowStock(item);
            } catch (Exception e) {
                log.warn("Failed to publish low-stock event for {}: {}", item.getItemCode(), e.getMessage());
            }
        }
    }

    private void publishLowStock(InventoryItem item) {
        String level = item.getAvailable() <= 0 ? "critical" : "low";
        outboxService.enqueue("inventory.low-stock", item.getItemCode(), InventoryLowStockEvent.builder()
            .tenantId(item.getTenantId())
            .itemId(item.getId())
            .itemCode(item.getItemCode())
            .name(item.getName())
            .quantity(item.getQuantity())
            .available(item.getAvailable())
            .reserved(item.getReservedQuantity() != null ? item.getReservedQuantity() : 0)
            .minStock(item.getMinStock())
            .status(level)
            .locationId(item.getLocationId())
            .build());
    }
}
