package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.CycleCountStatus;
import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.dto.CycleCountLineSubmitRequest;
import com.procurement.inventoryservice.dto.CycleCountRequest;
import com.procurement.inventoryservice.dto.CycleCountSubmitRequest;
import com.procurement.inventoryservice.entity.CycleCount;
import com.procurement.inventoryservice.entity.CycleCountLine;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockPosition;
import com.procurement.inventoryservice.repository.CycleCountLineRepository;
import com.procurement.inventoryservice.repository.CycleCountRepository;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.StockPositionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class CycleCountService {

    private final CycleCountRepository cycleCountRepository;
    private final CycleCountLineRepository cycleCountLineRepository;
    private final InventoryRepository inventoryRepository;
    private final StockPositionRepository positionRepository;
    private final MovementService movementService;
    private final LotSerialService lotSerialService;

    @Transactional
    public CycleCount create(CycleCountRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        CycleCount count = new CycleCount();
        count.setTenantId(tenantId);
        count.setLocationId(request.getLocationId());
        count.setStatus(CycleCountStatus.OPEN.name());
        count.setCountedBy(userId);
        count = cycleCountRepository.save(count);

        List<StockPosition> positions = positionRepository
            .findByTenantIdAndLocationId(tenantId, request.getLocationId());
        if (positions.isEmpty()) {
            // Fallback for tenants not yet backfilled to positions
            List<InventoryItem> items = inventoryRepository.findByLocationId(request.getLocationId()).stream()
                .filter(i -> tenantId.equals(i.getTenantId()))
                .toList();
            for (InventoryItem item : items) {
                saveLine(tenantId, count.getId(), item.getId(), item.getItemCode(),
                    item.getQuantity() != null ? item.getQuantity() : 0);
            }
        } else {
            for (StockPosition pos : positions) {
                if (pos.getOnHand() == null || pos.getOnHand() < 0) continue;
                saveLine(tenantId, count.getId(), pos.getItemId(), pos.getItemCode(),
                    pos.getOnHand() != null ? pos.getOnHand() : 0);
            }
        }
        return count;
    }

    private void saveLine(Long tenantId, Long cycleCountId, Long itemId, String itemCode, int systemQty) {
        CycleCountLine line = new CycleCountLine();
        line.setTenantId(tenantId);
        line.setCycleCountId(cycleCountId);
        line.setItemId(itemId);
        line.setItemCode(itemCode);
        line.setSystemQuantity(systemQty);
        line.setCountedQuantity(null);
        line.setVariance(null);
        cycleCountLineRepository.save(line);
    }

    @Transactional
    public CycleCount submit(Long cycleCountId, CycleCountSubmitRequest request) {
        CycleCount count = findOwned(cycleCountId);
        if (!CycleCountStatus.OPEN.name().equals(count.getStatus())) {
            throw new RuntimeException("Cycle count is not open");
        }
        Map<Long, CycleCountLineSubmitRequest> byId = new HashMap<>();
        for (CycleCountLineSubmitRequest lineReq : request.getLines()) {
            byId.put(lineReq.getLineId(), lineReq);
        }
        for (CycleCountLine line : cycleCountLineRepository.findByCycleCountId(cycleCountId)) {
            CycleCountLineSubmitRequest lineReq = byId.get(line.getId());
            if (lineReq == null || lineReq.getCountedQuantity() == null) continue;
            int qty = lineReq.getCountedQuantity();
            line.setCountedQuantity(qty);
            line.setVariance(qty - (line.getSystemQuantity() != null ? line.getSystemQuantity() : 0));
            if (lineReq.getLotNumber() != null) line.setLotNumber(lineReq.getLotNumber().trim());
            if (lineReq.getSerialNumber() != null) line.setSerialNumber(lineReq.getSerialNumber().trim());
            cycleCountLineRepository.save(line);
        }
        count.setStatus(CycleCountStatus.SUBMITTED.name());
        count.setSubmittedAt(LocalDateTime.now());
        return cycleCountRepository.save(count);
    }

    @Transactional
    public CycleCount post(Long cycleCountId, Long userId) {
        CycleCount count = findOwned(cycleCountId);
        if (!CycleCountStatus.SUBMITTED.name().equals(count.getStatus())
                && !CycleCountStatus.OPEN.name().equals(count.getStatus())) {
            throw new RuntimeException("Cycle count must be submitted before posting");
        }
        for (CycleCountLine line : cycleCountLineRepository.findByCycleCountId(cycleCountId)) {
            if (line.getCountedQuantity() == null || line.getVariance() == null || line.getVariance() == 0) {
                continue;
            }
            InventoryItem item = inventoryRepository.findById(line.getItemId())
                .orElseThrow(() -> new RuntimeException("Item not found: " + line.getItemId()));
            movementService.adjust(item, line.getVariance(), "COUNT_VARIANCE",
                "Cycle count #" + cycleCountId, count.getLocationId(), userId,
                ReferenceType.CYCLE_COUNT.name(), cycleCountId,
                line.getLotNumber(), line.getSerialNumber());
            // Reconcile lot quantity when lot identity was counted
            if (line.getLotNumber() != null && !line.getLotNumber().isBlank()
                    && line.getVariance() != 0) {
                lotSerialService.reconcileLotQuantity(
                    item, count.getLocationId(), line.getLotNumber(), line.getCountedQuantity());
            }
        }
        count.setStatus(CycleCountStatus.POSTED.name());
        count.setPostedAt(LocalDateTime.now());
        return cycleCountRepository.save(count);
    }

    @Transactional(readOnly = true)
    public List<CycleCount> list() {
        return cycleCountRepository.findByTenantId(TenantContext.requireCurrentTenant());
    }

    @Transactional(readOnly = true)
    public List<CycleCountLine> getLines(Long cycleCountId) {
        findOwned(cycleCountId);
        return cycleCountLineRepository.findByCycleCountId(cycleCountId);
    }

    private CycleCount findOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        CycleCount count = cycleCountRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Cycle count not found: " + id));
        if (!tenantId.equals(count.getTenantId())) {
            throw new RuntimeException("Cycle count not found: " + id);
        }
        return count;
    }
}
