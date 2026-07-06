package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.ReplenishmentSuggestion;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.ReplenishmentSuggestionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic replenishment: net need = reorderPoint + safetyStock − available − onOrder.
 * Suggestions are reviewed (OPEN → APPROVED / DISMISSED), not auto-ordered.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReplenishmentService {

    private final InventoryRepository inventoryRepository;
    private final ReplenishmentSuggestionRepository suggestionRepository;
    private final PurchaseSupplyService purchaseSupplyService;

    @Transactional
    public List<ReplenishmentSuggestion> generate() {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<ReplenishmentSuggestion> created = new ArrayList<>();

        for (InventoryItem item : inventoryRepository.findByTenantId(tenantId)) {
            int available = item.getAvailable();
            int onOrder = purchaseSupplyService.onOrderQty(tenantId, item.getItemCode());
            int projected = available + onOrder;
            int point = item.effectiveReorderPoint() + item.effectiveSafetyStock();
            if (projected > point) continue;

            int need = point - projected;
            int suggested = Math.max(need, item.effectiveReorderQuantity());
            if (item.getMaxStock() != null && item.getMaxStock() > 0) {
                int toMax = item.getMaxStock() - projected;
                if (toMax > 0) suggested = Math.max(suggested, toMax);
            }
            if (suggested <= 0) continue;

            // Upsert OPEN suggestion per item
            ReplenishmentSuggestion suggestion = suggestionRepository
                .findByTenantIdAndItemIdAndStatus(tenantId, item.getId(), "OPEN")
                .orElseGet(ReplenishmentSuggestion::new);
            suggestion.setTenantId(tenantId);
            suggestion.setItemId(item.getId());
            suggestion.setItemCode(item.getItemCode());
            suggestion.setItemName(item.getName());
            suggestion.setSuggestedQty(suggested);
            suggestion.setAvailable(available);
            suggestion.setOnOrder(onOrder);
            suggestion.setProjectedAvailable(projected);
            suggestion.setReorderPoint(item.effectiveReorderPoint());
            suggestion.setSafetyStock(item.effectiveSafetyStock());
            suggestion.setReason(available <= 0 ? "OUT_OF_STOCK"
                : onOrder > 0 ? "BELOW_REORDER_AFTER_ON_ORDER" : "BELOW_REORDER_POINT");
            suggestion.setStatus("OPEN");
            created.add(suggestionRepository.save(suggestion));
        }
        log.info("Generated/updated {} replenishment suggestions for tenant {}", created.size(), tenantId);
        return created;
    }

    @Transactional(readOnly = true)
    public List<ReplenishmentSuggestion> list(String status) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            return suggestionRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(
                tenantId, status.trim().toUpperCase());
        }
        return suggestionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional
    public ReplenishmentSuggestion approve(Long id, Long userId, Long requisitionId) {
        ReplenishmentSuggestion s = requireOwned(id);
        if (!"OPEN".equals(s.getStatus()) && !"APPROVED".equals(s.getStatus())) {
            throw new InventoryException("Only OPEN or APPROVED suggestions can be approved/ordered");
        }
        if (s.getApprovedBy() == null) {
            s.setApprovedBy(userId);
            s.setApprovedAt(LocalDateTime.now());
        }
        if (requisitionId != null) {
            s.setRequisitionId(requisitionId);
            s.setStatus("ORDERED");
        } else {
            s.setStatus("APPROVED");
        }
        return suggestionRepository.save(s);
    }

    @Transactional
    public ReplenishmentSuggestion linkRequisition(Long id, Long requisitionId) {
        if (requisitionId == null) {
            throw new InventoryException("requisitionId is required");
        }
        ReplenishmentSuggestion s = requireOwned(id);
        if (!"OPEN".equals(s.getStatus()) && !"APPROVED".equals(s.getStatus())) {
            throw new InventoryException("Cannot link requisition in status " + s.getStatus());
        }
        s.setRequisitionId(requisitionId);
        s.setStatus("ORDERED");
        if (s.getApprovedAt() == null) {
            s.setApprovedAt(LocalDateTime.now());
        }
        return suggestionRepository.save(s);
    }

    /** When a PO is approved from a linked requisition, stamp poId on matching suggestions. */
    @Transactional
    public int linkPoByRequisition(Long tenantId, Long requisitionId, Long poId) {
        if (tenantId == null || requisitionId == null || poId == null) return 0;
        int n = 0;
        for (ReplenishmentSuggestion s : suggestionRepository.findByTenantIdAndRequisitionId(tenantId, requisitionId)) {
            s.setPoId(poId);
            suggestionRepository.save(s);
            n++;
        }
        return n;
    }

    @Transactional
    public ReplenishmentSuggestion dismiss(Long id) {
        ReplenishmentSuggestion s = requireOwned(id);
        if (!"OPEN".equals(s.getStatus()) && !"APPROVED".equals(s.getStatus())) {
            throw new InventoryException("Cannot dismiss suggestion in status " + s.getStatus());
        }
        s.setStatus("DISMISSED");
        return suggestionRepository.save(s);
    }

    private ReplenishmentSuggestion requireOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        ReplenishmentSuggestion s = suggestionRepository.findById(id)
            .orElseThrow(() -> new InventoryException("Suggestion not found: " + id));
        if (!tenantId.equals(s.getTenantId())) {
            throw new InventoryException("Suggestion not found: " + id);
        }
        return s;
    }
}
