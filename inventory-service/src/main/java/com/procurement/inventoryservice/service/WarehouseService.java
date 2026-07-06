package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.dto.*;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.entity.StockMovement;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class WarehouseService {

    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final MovementService movementService;
    private final StockPositionService positionService;
    private final LocationService locationService;
    private final LotSerialService lotSerialService;
    private final UomConversionService uomConversionService;
    private final PurchaseSupplyService purchaseSupplyService;

    @Transactional
    public StockMovement receive(WarehouseReceiveRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = findItem(tenantId, request.getItemCode());
        Long locationId = request.getLocationId();
        if (locationId == null) {
            locationId = locationService.ensureStaging(tenantId).getId();
        } else {
            assertLocation(tenantId, locationId);
        }

        int qty = request.getQuantity();
        if (request.getUom() != null && !request.getUom().isBlank()) {
            qty = uomConversionService.toBaseQuantity(item, qty, request.getUom());
        }

        String refType = request.getReferenceType() != null
            ? request.getReferenceType() : ReferenceType.MANUAL.name();
        Long refId = request.getReferenceId();
        java.math.BigDecimal unitCost = request.getUnitCost();

        if (request.getSupplyLineId() != null) {
            PurchaseSupplyService.SupplyReceiveResult supplyResult =
                purchaseSupplyService.receiveAgainstLine(tenantId, request.getSupplyLineId(), qty, locationId);
            if (!item.getItemCode().equalsIgnoreCase(supplyResult.itemCode())) {
                throw new InventoryException("Supply line item " + supplyResult.itemCode()
                    + " does not match receive item " + item.getItemCode());
            }
            refType = ReferenceType.PO.name();
            refId = supplyResult.poId();
            if (unitCost == null) unitCost = supplyResult.unitCost();
        }

        StockMovement movement = movementService.receive(
            item, qty, null, request.getNotes(),
            locationId, userId, refType, refId,
            request.getLotNumber(), null, unitCost);

        lotSerialService.recordReceipt(item, qty, locationId, request.getLotNumber(),
            request.getSerialNumbers(), request.getExpiryDate(), refType, refId,
            Boolean.TRUE.equals(request.getQuarantine()));
        return movement;
    }

    @Transactional
    public StockMovement putaway(PutawayRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = findItem(tenantId, request.getItemCode());
        assertLocation(tenantId, request.getFromLocationId());
        assertLocation(tenantId, request.getToLocationId());
        return movementService.putaway(
            item, request.getQuantity(),
            request.getFromLocationId(), request.getToLocationId(),
            request.getLotNumber(), request.getSerialNumbers(), request.getNotes(), userId);
    }

    @Transactional
    public StockMovement pick(PickRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = findItem(tenantId, request.getItemCode());
        assertLocation(tenantId, request.getLocationId());

        int qty = request.getQuantity();
        if (request.getUom() != null && !request.getUom().isBlank()) {
            qty = uomConversionService.toBaseQuantity(item, qty, request.getUom());
        }

        return movementService.pick(
            item, qty, request.getLocationId(), request.getNotes(), userId,
            request.getReferenceType() != null ? request.getReferenceType() : ReferenceType.MANUAL.name(),
            request.getReferenceId(), request.getLotNumber(), request.getSerialNumbers());
    }

    @Transactional(readOnly = true)
    public BarcodeLookupResponse lookup(String barcode) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String code = barcode != null ? barcode.trim() : "";
        if (code.isEmpty()) throw new InventoryException("Barcode / item code is required");

        InventoryItem item = inventoryRepository.findByTenantIdAndBarcode(tenantId, code)
            .or(() -> inventoryRepository.findByTenantIdAndItemCode(tenantId, code))
            .orElseThrow(() -> new InventoryException("No item found for barcode/code: " + code));

        List<StockPositionResponse> positions = positionService.listByItem(item.getId());
        return BarcodeLookupResponse.builder()
            .itemId(item.getId())
            .itemCode(item.getItemCode())
            .barcode(item.getBarcode())
            .name(item.getName())
            .unit(item.getUnit())
            .baseUom(item.getBaseUom())
            .itemType(item.getItemType())
            .trackingMode(item.getTrackingMode())
            .quantityOnHand(item.getQuantity())
            .available(item.getAvailable())
            .defaultLocationId(item.getLocationId())
            .positions(positions)
            .build();
    }

    @Transactional(readOnly = true)
    public List<StockPositionResponse> positionsForItem(Long itemId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findById(itemId)
            .orElseThrow(() -> new RuntimeException("Item not found"));
        if (!tenantId.equals(item.getTenantId())) throw new RuntimeException("Item not found");
        return positionService.listByItem(itemId);
    }

    @Transactional(readOnly = true)
    public List<StockPositionResponse> positionsForLocation(Long locationId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        assertLocation(tenantId, locationId);
        return positionService.listByLocation(locationId);
    }

    private InventoryItem findItem(Long tenantId, String itemCode) {
        return inventoryRepository.findByTenantIdAndItemCode(tenantId, itemCode.trim())
            .orElseThrow(() -> new RuntimeException("Item not found: " + itemCode));
    }

    private void assertLocation(Long tenantId, Long locationId) {
        Location loc = locationRepository.findById(locationId)
            .orElseThrow(() -> new RuntimeException("Location not found: " + locationId));
        if (!tenantId.equals(loc.getTenantId())) {
            throw new RuntimeException("Location not found: " + locationId);
        }
        if (!loc.isActive()) {
            throw new RuntimeException("Location is inactive: " + loc.getCode());
        }
    }
}
