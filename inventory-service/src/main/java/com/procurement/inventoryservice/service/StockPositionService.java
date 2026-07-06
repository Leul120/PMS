package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.StockPositionResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.entity.StockPosition;
import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.repository.StockPositionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.StaleObjectStateException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StockPositionService {

    private final StockPositionRepository positionRepository;
    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final InventoryConfigService configService;
    private final LocationService locationService;

    @Transactional
    public StockPosition findOrCreate(InventoryItem item, Long locationId) {
        Long tenantId = item.getTenantId();
        Long locId = resolveLocationId(tenantId, item, locationId);
        return positionRepository.findByTenantIdAndItemIdAndLocationId(tenantId, item.getId(), locId)
            .orElseGet(() -> {
                try {
                    StockPosition pos = new StockPosition();
                    pos.setTenantId(tenantId);
                    pos.setItemId(item.getId());
                    pos.setItemCode(item.getItemCode());
                    pos.setLocationId(locId);
                    pos.setOnHand(0);
                    pos.setReserved(0);
                    pos.setVersion(0L);
                    return positionRepository.saveAndFlush(pos);
                } catch (Exception e) {
                    // Concurrent create — re-read winner
                    return positionRepository.findByTenantIdAndItemIdAndLocationId(tenantId, item.getId(), locId)
                        .orElseThrow(() -> new InventoryException(
                            "Failed to create stock position for " + item.getItemCode()));
                }
            });
    }

    @Transactional
    public Long resolveLocationId(Long tenantId, InventoryItem item, Long locationId) {
        if (locationId != null) return locationId;
        if (item.getLocationId() != null) return item.getLocationId();
        TenantInventoryConfig config = configService.getOrCreate(tenantId);
        if (config.getDefaultLocationId() != null) return config.getDefaultLocationId();
        return locationService.ensureDefaultWarehouse(tenantId).getId();
    }

    @Transactional
    public PositionDeltaResult apply(InventoryItem item, Long locationId, int onHandDelta, int reservedDelta,
                                     boolean allowNegative) {
        try {
            return applyOnce(item, locationId, onHandDelta, reservedDelta, allowNegative);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException | StaleObjectStateException e) {
            throw new InventoryException(
                "Stock was updated concurrently for " + item.getItemCode() + " — please retry");
        }
    }

    private PositionDeltaResult applyOnce(InventoryItem item, Long locationId, int onHandDelta, int reservedDelta,
                                          boolean allowNegative) {
        StockPosition pos = findOrCreate(item, locationId);
        // Re-fetch to get current version after concurrent updates
        pos = positionRepository.findById(pos.getId()).orElse(pos);

        int onHandBefore = pos.getOnHand() != null ? pos.getOnHand() : 0;
        int reservedBefore = pos.getReserved() != null ? pos.getReserved() : 0;
        int onHandAfter = onHandBefore + onHandDelta;
        int reservedAfter = reservedBefore + reservedDelta;

        if (onHandAfter < 0 && !allowNegative) {
            throw new InventoryException("Insufficient stock for " + item.getItemCode()
                + " at location " + pos.getLocationId()
                + ": onHand=" + onHandBefore + ", change=" + onHandDelta);
        }
        if (reservedAfter < 0) {
            throw new InventoryException("Cannot release more than reserved for " + item.getItemCode()
                + " at location " + pos.getLocationId());
        }
        int availableAfter = onHandAfter - reservedAfter;
        if (availableAfter < 0 && !allowNegative
                && (reservedDelta > 0 || onHandDelta < 0)) {
            throw new InventoryException("Insufficient available stock for " + item.getItemCode()
                + " at location " + pos.getLocationId()
                + ": available=" + (onHandBefore - reservedBefore));
        }

        pos.setOnHand(onHandAfter);
        pos.setReserved(reservedAfter);
        positionRepository.saveAndFlush(pos);
        syncItemRollup(item);
        return new PositionDeltaResult(pos.getLocationId(), onHandBefore, onHandAfter, reservedBefore, reservedAfter);
    }

    @Transactional
    public void syncItemRollup(InventoryItem item) {
        Integer onHand = positionRepository.sumOnHand(item.getTenantId(), item.getId());
        Integer reserved = positionRepository.sumReserved(item.getTenantId(), item.getId());
        item.setQuantity(onHand != null ? onHand : 0);
        item.setReservedQuantity(reserved != null ? reserved : 0);
        List<StockPosition> positions = positionRepository.findByTenantIdAndItemId(item.getTenantId(), item.getId());
        positions.stream()
            .filter(p -> p.getOnHand() != null && p.getOnHand() > 0)
            .max((a, b) -> Integer.compare(a.getOnHand(), b.getOnHand()))
            .ifPresent(p -> item.setLocationId(p.getLocationId()));
        inventoryRepository.save(item);
    }

    @Transactional
    public void ensurePositionFromItem(InventoryItem item) {
        if (item.getQuantity() == null || item.getQuantity() == 0) {
            findOrCreate(item, item.getLocationId());
            return;
        }
        List<StockPosition> existing = positionRepository.findByTenantIdAndItemId(item.getTenantId(), item.getId());
        if (!existing.isEmpty()) return;
        StockPosition pos = findOrCreate(item, item.getLocationId());
        pos.setOnHand(item.getQuantity());
        pos.setReserved(item.getReservedQuantity() != null ? item.getReservedQuantity() : 0);
        positionRepository.save(pos);
        log.info("Backfilled stock position for {} qty={} at loc={}",
            item.getItemCode(), pos.getOnHand(), pos.getLocationId());
    }

    @Transactional(readOnly = true)
    public List<StockPositionResponse> listByItem(Long itemId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return positionRepository.findByTenantIdAndItemId(tenantId, itemId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<StockPositionResponse> listByLocation(Long locationId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return positionRepository.findByTenantIdAndLocationId(tenantId, locationId).stream()
            .map(this::toResponse)
            .toList();
    }

    private StockPositionResponse toResponse(StockPosition p) {
        String locCode = null;
        String locName = null;
        if (p.getLocationId() != null) {
            Location loc = locationRepository.findById(p.getLocationId()).orElse(null);
            if (loc != null) {
                locCode = loc.getCode();
                locName = loc.getName();
            }
        }
        return StockPositionResponse.builder()
            .id(p.getId())
            .itemId(p.getItemId())
            .itemCode(p.getItemCode())
            .locationId(p.getLocationId())
            .locationCode(locCode)
            .locationName(locName)
            .onHand(p.getOnHand())
            .reserved(p.getReserved())
            .available(p.getAvailable())
            .build();
    }

    public record PositionDeltaResult(Long locationId, int onHandBefore, int onHandAfter,
                                      int reservedBefore, int reservedAfter) {}
}
