package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.ValuationReportResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockCostLayer;
import com.procurement.inventoryservice.entity.StockMovement;
import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.StockCostLayerRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ValuationService {

    private final InventoryRepository inventoryRepository;
    private final StockCostLayerRepository costLayerRepository;
    private final InventoryConfigService configService;

    @Transactional
    public void recordReceiptCost(InventoryItem item, int quantity, BigDecimal unitCost, StockMovement movement) {
        if (unitCost == null || quantity <= 0) return;
        Long tenantId = item.getTenantId();
        TenantInventoryConfig config = configService.getOrCreate(tenantId);
        String method = config.getValuationMethod() != null ? config.getValuationMethod().toUpperCase() : "AVERAGE";

        movement.setUnitCost(unitCost);
        movement.setTotalCost(unitCost.multiply(BigDecimal.valueOf(quantity)).setScale(6, RoundingMode.HALF_UP));

        if ("FIFO".equals(method)) {
            StockCostLayer layer = new StockCostLayer();
            layer.setTenantId(tenantId);
            layer.setItemId(item.getId());
            layer.setItemCode(item.getItemCode());
            layer.setRemainingQuantity(quantity);
            layer.setUnitCost(unitCost);
            layer.setSourceMovementId(movement.getId());
            costLayerRepository.save(layer);
        }

        // Always maintain average for reporting fallback
        int qtyBefore = movement.getQuantityBefore() != null ? movement.getQuantityBefore() : 0;
        BigDecimal prevAvg = item.getAverageUnitCost() != null ? item.getAverageUnitCost() : BigDecimal.ZERO;
        BigDecimal prevValue = prevAvg.multiply(BigDecimal.valueOf(Math.max(qtyBefore, 0)));
        BigDecimal newValue = prevValue.add(unitCost.multiply(BigDecimal.valueOf(quantity)));
        int qtyAfter = movement.getQuantityAfter() != null ? movement.getQuantityAfter() : qtyBefore + quantity;
        if (qtyAfter > 0) {
            item.setAverageUnitCost(newValue.divide(BigDecimal.valueOf(qtyAfter), 6, RoundingMode.HALF_UP));
        } else {
            item.setAverageUnitCost(unitCost);
        }
        inventoryRepository.save(item);
    }

    /**
     * Consume cost layers (FIFO) or average cost on issue; stamp COGS onto the movement.
     */
    @Transactional
    public void recordIssueCost(InventoryItem item, int quantity, StockMovement movement) {
        if (quantity <= 0) return;
        Long tenantId = item.getTenantId();
        TenantInventoryConfig config = configService.getOrCreate(tenantId);
        String method = config.getValuationMethod() != null ? config.getValuationMethod().toUpperCase() : "AVERAGE";

        BigDecimal totalCost;
        BigDecimal unitCost;

        if ("FIFO".equals(method)) {
            List<StockCostLayer> layers = costLayerRepository
                .findByTenantIdAndItemIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(
                    tenantId, item.getId(), 0);
            int remaining = quantity;
            totalCost = BigDecimal.ZERO;
            for (StockCostLayer layer : layers) {
                if (remaining <= 0) break;
                int take = Math.min(layer.getRemainingQuantity(), remaining);
                totalCost = totalCost.add(layer.getUnitCost().multiply(BigDecimal.valueOf(take)));
                layer.setRemainingQuantity(layer.getRemainingQuantity() - take);
                costLayerRepository.save(layer);
                remaining -= take;
            }
            if (remaining > 0) {
                BigDecimal fallback = item.getAverageUnitCost() != null ? item.getAverageUnitCost() : BigDecimal.ZERO;
                totalCost = totalCost.add(fallback.multiply(BigDecimal.valueOf(remaining)));
                log.warn("FIFO layers exhausted for {} — used average for {} units", item.getItemCode(), remaining);
            }
            unitCost = totalCost.divide(BigDecimal.valueOf(quantity), 6, RoundingMode.HALF_UP);
        } else {
            unitCost = item.getAverageUnitCost() != null ? item.getAverageUnitCost() : BigDecimal.ZERO;
            totalCost = unitCost.multiply(BigDecimal.valueOf(quantity)).setScale(6, RoundingMode.HALF_UP);
        }

        movement.setUnitCost(unitCost);
        movement.setTotalCost(totalCost);
    }

    @Transactional(readOnly = true)
    public ValuationReportResponse report() {
        Long tenantId = TenantContext.requireCurrentTenant();
        TenantInventoryConfig config = configService.getOrCreate(tenantId);
        String method = config.getValuationMethod() != null ? config.getValuationMethod().toUpperCase() : "AVERAGE";

        List<InventoryItem> items = inventoryRepository.findByTenantId(tenantId);
        List<ValuationReportResponse.ValuationLineResponse> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (InventoryItem item : items) {
            int qty = item.getQuantity() != null ? item.getQuantity() : 0;
            if (qty <= 0) continue;

            BigDecimal unitCost;
            String basis;
            if ("FIFO".equals(method)) {
                List<StockCostLayer> layers = costLayerRepository
                    .findByTenantIdAndItemIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(
                        tenantId, item.getId(), 0);
                BigDecimal layerValue = BigDecimal.ZERO;
                int layerQty = 0;
                for (StockCostLayer layer : layers) {
                    layerValue = layerValue.add(layer.getUnitCost()
                        .multiply(BigDecimal.valueOf(layer.getRemainingQuantity())));
                    layerQty += layer.getRemainingQuantity();
                }
                if (layerQty > 0) {
                    unitCost = layerValue.divide(BigDecimal.valueOf(layerQty), 6, RoundingMode.HALF_UP);
                    basis = "FIFO_LAYERS";
                } else {
                    unitCost = item.getAverageUnitCost() != null ? item.getAverageUnitCost() : BigDecimal.ZERO;
                    basis = "AVERAGE_FALLBACK";
                }
            } else {
                unitCost = item.getAverageUnitCost() != null ? item.getAverageUnitCost() : BigDecimal.ZERO;
                basis = "AVERAGE";
            }

            BigDecimal extended = unitCost.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            total = total.add(extended);
            lines.add(ValuationReportResponse.ValuationLineResponse.builder()
                .itemId(item.getId())
                .itemCode(item.getItemCode())
                .name(item.getName())
                .quantityOnHand(qty)
                .unitCost(unitCost)
                .extendedValue(extended)
                .costingBasis(basis)
                .build());
        }

        return ValuationReportResponse.builder()
            .valuationMethod(method)
            .totalInventoryValue(total.setScale(2, RoundingMode.HALF_UP))
            .lines(lines)
            .build();
    }
}
