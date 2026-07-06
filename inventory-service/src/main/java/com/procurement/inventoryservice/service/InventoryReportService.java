package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.StockReportResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockMovement;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.StockMovementRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class InventoryReportService {

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final PurchaseSupplyService purchaseSupplyService;

    @Transactional(readOnly = true)
    public StockReportResponse aging(int inactiveDaysThreshold) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Map<Long, LocalDateTime> lastMove = lastMovementByItem(tenantId);
        LocalDateTime now = LocalDateTime.now();
        List<StockReportResponse.Line> lines = new ArrayList<>();

        for (InventoryItem item : inventoryRepository.findByTenantId(tenantId)) {
            LocalDateTime last = lastMove.get(item.getId());
            int days = last == null
                ? (item.getCreatedAt() != null
                    ? (int) ChronoUnit.DAYS.between(item.getCreatedAt(), now)
                    : 9999)
                : (int) ChronoUnit.DAYS.between(last, now);
            if (days < inactiveDaysThreshold && item.getQuantity() != null && item.getQuantity() > 0) {
                // still include all for aging view; UI can filter
            }
            lines.add(StockReportResponse.Line.builder()
                .itemId(item.getId())
                .itemCode(item.getItemCode())
                .name(item.getName())
                .category(item.getCategory())
                .quantity(item.getQuantity())
                .available(item.getAvailable())
                .daysSinceMovement(days)
                .build());
        }
        lines.sort(Comparator.comparingInt((StockReportResponse.Line l) ->
            l.getDaysSinceMovement() != null ? l.getDaysSinceMovement() : 0).reversed());
        return StockReportResponse.builder().reportType("AGING").lines(lines).build();
    }

    @Transactional(readOnly = true)
    public StockReportResponse abcAnalysis() {
        Long tenantId = TenantContext.requireCurrentTenant();
        Map<Long, Double> usage = new HashMap<>();
        for (StockMovement m : movementRepository.findByTenantId(tenantId)) {
            if (m.getQuantityDelta() == null || m.getQuantityDelta() >= 0) continue;
            String type = m.getMovementType() != null ? m.getMovementType().toUpperCase(Locale.ROOT) : "";
            if (!type.equals("ISSUE") && !type.equals("PICK")) continue;
            usage.merge(m.getItemId(), (double) Math.abs(m.getQuantityDelta()), Double::sum);
        }

        List<InventoryItem> items = inventoryRepository.findByTenantId(tenantId);
        double totalUsage = usage.values().stream().mapToDouble(Double::doubleValue).sum();
        List<StockReportResponse.Line> ranked = new ArrayList<>();
        for (InventoryItem item : items) {
            double u = usage.getOrDefault(item.getId(), 0.0);
            ranked.add(StockReportResponse.Line.builder()
                .itemId(item.getId())
                .itemCode(item.getItemCode())
                .name(item.getName())
                .category(item.getCategory())
                .quantity(item.getQuantity())
                .available(item.getAvailable())
                .annualUsage(u)
                .valueShare(totalUsage > 0 ? u / totalUsage : 0.0)
                .build());
        }
        ranked.sort(Comparator.comparingDouble((StockReportResponse.Line l) ->
            l.getAnnualUsage() != null ? l.getAnnualUsage() : 0.0).reversed());

        double cumulative = 0;
        for (StockReportResponse.Line line : ranked) {
            cumulative += line.getValueShare() != null ? line.getValueShare() : 0;
            if (cumulative <= 0.8) line.setAbcClass("A");
            else if (cumulative <= 0.95) line.setAbcClass("B");
            else line.setAbcClass("C");
        }
        return StockReportResponse.builder().reportType("ABC").lines(ranked).build();
    }

    @Transactional(readOnly = true)
    public StockReportResponse deadStock(int inactiveDays) {
        StockReportResponse aging = aging(inactiveDays);
        List<StockReportResponse.Line> dead = aging.getLines().stream()
            .filter(l -> l.getQuantity() != null && l.getQuantity() > 0)
            .filter(l -> l.getDaysSinceMovement() != null && l.getDaysSinceMovement() >= inactiveDays)
            .toList();
        return StockReportResponse.builder().reportType("DEAD_STOCK").lines(dead).build();
    }

    @Transactional(readOnly = true)
    public StockReportResponse reorderSuggestions() {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<StockReportResponse.Line> lines = new ArrayList<>();
        for (InventoryItem item : inventoryRepository.findByTenantId(tenantId)) {
            int available = item.getAvailable();
            int onOrder = purchaseSupplyService.onOrderQty(tenantId, item.getItemCode());
            int projected = available + onOrder;
            int point = item.effectiveReorderPoint() + item.effectiveSafetyStock();
            if (projected > point) continue;
            int need = point - projected;
            int suggested = Math.max(need, item.effectiveReorderQuantity());
            // Cap to fill toward max when configured
            if (item.getMaxStock() != null && item.getMaxStock() > 0) {
                int toMax = item.getMaxStock() - projected;
                if (toMax > 0) suggested = Math.max(suggested, toMax);
            }
            lines.add(StockReportResponse.Line.builder()
                .itemId(item.getId())
                .itemCode(item.getItemCode())
                .name(item.getName())
                .category(item.getCategory())
                .quantity(item.getQuantity())
                .available(available)
                .onOrder(onOrder)
                .projectedAvailable(projected)
                .reorderPoint(item.effectiveReorderPoint())
                .safetyStock(item.effectiveSafetyStock())
                .leadTimeDays(item.getLeadTimeDays())
                .reorderQuantity(item.getReorderQuantity())
                .suggestedOrderQty(suggested)
                .reason(available <= 0 ? "OUT_OF_STOCK"
                    : onOrder > 0 ? "BELOW_REORDER_AFTER_ON_ORDER" : "BELOW_REORDER_POINT")
                .build());
        }
        lines.sort(Comparator.comparingInt(l -> l.getProjectedAvailable() != null
            ? l.getProjectedAvailable() : (l.getAvailable() != null ? l.getAvailable() : 0)));
        return StockReportResponse.builder().reportType("REORDER").lines(lines).build();
    }

    private Map<Long, LocalDateTime> lastMovementByItem(Long tenantId) {
        Map<Long, LocalDateTime> map = new HashMap<>();
        for (StockMovement m : movementRepository.findByTenantId(tenantId)) {
            if (m.getItemId() == null || m.getCreatedAt() == null) continue;
            map.merge(m.getItemId(), m.getCreatedAt(),
                (a, b) -> a.isAfter(b) ? a : b);
        }
        return map;
    }
}
