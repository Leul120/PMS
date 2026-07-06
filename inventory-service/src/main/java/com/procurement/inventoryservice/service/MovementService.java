package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.MovementType;
import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.domain.TrackingModes;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockMovement;
import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.StockMovementRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Single entry point for on-hand / reserved stock changes.
 * Position ledger is authoritative; lot/serial side-effects are applied for tracked items.
 */
@Service
@Slf4j
public class MovementService {

    private final StockMovementRepository movementRepository;
    private final InventoryConfigService configService;
    private final ValuationService valuationService;
    private final StockPositionService positionService;
    private final LotSerialService lotSerialService;

    public MovementService(StockMovementRepository movementRepository,
                           InventoryConfigService configService,
                           @Lazy ValuationService valuationService,
                           StockPositionService positionService,
                           @Lazy LotSerialService lotSerialService) {
        this.movementRepository = movementRepository;
        this.configService = configService;
        this.valuationService = valuationService;
        this.positionService = positionService;
        this.lotSerialService = lotSerialService;
    }

    @Transactional
    public StockMovement adjust(InventoryItem item, int quantityDelta, String reasonCode, String notes,
                                Long locationId, Long performedBy, String referenceType, Long referenceId,
                                String lotNumber, String serialNumber) {
        List<String> serials = serialNumber != null && !serialNumber.isBlank()
            ? List.of(serialNumber) : null;
        return apply(item, MovementType.ADJUSTMENT.name(), quantityDelta, 0, reasonCode, notes,
            locationId, performedBy, referenceType, referenceId, lotNumber, serials, null, false);
    }

    @Transactional
    public StockMovement receive(InventoryItem item, int quantity, String reasonCode, String notes,
                                 Long locationId, Long performedBy, String referenceType, Long referenceId,
                                 String lotNumber, String serialNumber) {
        return receive(item, quantity, reasonCode, notes, locationId, performedBy,
            referenceType, referenceId, lotNumber, serialNumber, null);
    }

    @Transactional
    public StockMovement receive(InventoryItem item, int quantity, String reasonCode, String notes,
                                 Long locationId, Long performedBy, String referenceType, Long referenceId,
                                 String lotNumber, String serialNumber, BigDecimal unitCost) {
        if (quantity <= 0) throw new InventoryException("Receipt quantity must be positive");
        List<String> serials = serialNumber != null && !serialNumber.isBlank()
            ? List.of(serialNumber) : null;
        return apply(item, MovementType.RECEIPT.name(), quantity, 0, reasonCode, notes,
            locationId, performedBy, referenceType, referenceId, lotNumber, serials, unitCost, false);
    }

    @Transactional
    public StockMovement issue(InventoryItem item, int quantity, String reasonCode, String notes,
                               Long locationId, Long performedBy, String referenceType, Long referenceId) {
        return issue(item, quantity, reasonCode, notes, locationId, performedBy,
            referenceType, referenceId, null, null);
    }

    @Transactional
    public StockMovement issue(InventoryItem item, int quantity, String reasonCode, String notes,
                               Long locationId, Long performedBy, String referenceType, Long referenceId,
                               String lotNumber, List<String> serialNumbers) {
        if (quantity <= 0) throw new InventoryException("Issue quantity must be positive");
        return apply(item, MovementType.ISSUE.name(), -quantity, 0, reasonCode, notes,
            locationId, performedBy, referenceType, referenceId, lotNumber, serialNumbers, null, true);
    }

    @Transactional
    public StockMovement pick(InventoryItem item, int quantity, Long locationId, String notes,
                              Long performedBy, String referenceType, Long referenceId,
                              String lotNumber, List<String> serialNumbers) {
        if (quantity <= 0) throw new InventoryException("Pick quantity must be positive");
        return apply(item, MovementType.PICK.name(), -quantity, 0, null,
            notes != null ? notes : "Warehouse pick",
            locationId, performedBy, referenceType, referenceId, lotNumber, serialNumbers, null, true);
    }

    /** Backward-compatible overload. */
    @Transactional
    public StockMovement pick(InventoryItem item, int quantity, Long locationId, String notes,
                              Long performedBy, String referenceType, Long referenceId, String lotNumber) {
        return pick(item, quantity, locationId, notes, performedBy, referenceType, referenceId, lotNumber, null);
    }

    @Transactional
    public StockMovement reserve(InventoryItem item, int quantity, String referenceType, Long referenceId) {
        if (quantity <= 0) throw new InventoryException("Reserve quantity must be positive");
        return apply(item, MovementType.RESERVE.name(), 0, quantity, null, "Reservation",
            item.getLocationId(), null, referenceType, referenceId, null, null, null, false);
    }

    @Transactional
    public StockMovement release(InventoryItem item, int quantity, String referenceType, Long referenceId) {
        if (quantity <= 0) throw new InventoryException("Release quantity must be positive");
        return apply(item, MovementType.RELEASE.name(), 0, -quantity, null, "Release reservation",
            item.getLocationId(), null, referenceType, referenceId, null, null, null, false);
    }

    @Transactional
    public StockMovement transferOut(InventoryItem item, int quantity, Long fromLocationId,
                                     Long transferId, String lotNumber, List<String> serialNumbers) {
        return apply(item, MovementType.TRANSFER_OUT.name(), -quantity, 0, null, "Transfer out",
            fromLocationId, null, ReferenceType.TRANSFER.name(), transferId, lotNumber, serialNumbers, null, true);
    }

    @Transactional
    public StockMovement transferOut(InventoryItem item, int quantity, Long fromLocationId,
                                     Long transferId, String lotNumber) {
        return transferOut(item, quantity, fromLocationId, transferId, lotNumber, null);
    }

    /** Position change only — caller already applied lot/serial side-effects. */
    @Transactional
    public StockMovement transferOutPositionOnly(InventoryItem item, int quantity, Long fromLocationId,
                                                 Long transferId, String lotNumber) {
        return apply(item, MovementType.TRANSFER_OUT.name(), -quantity, 0, null, "Transfer out",
            fromLocationId, null, ReferenceType.TRANSFER.name(), transferId, lotNumber, null, null, false);
    }

    @Transactional
    public StockMovement transferIn(InventoryItem item, int quantity, Long toLocationId,
                                    Long transferId, String lotNumber) {
        return apply(item, MovementType.TRANSFER_IN.name(), quantity, 0, null, "Transfer in",
            toLocationId, null, ReferenceType.TRANSFER.name(), transferId, lotNumber, null, null, false);
    }

    @Transactional
    public StockMovement putaway(InventoryItem item, int quantity, Long fromLocationId, Long toLocationId,
                                 String lotNumber, String notes, Long performedBy) {
        return putaway(item, quantity, fromLocationId, toLocationId, lotNumber, null, notes, performedBy);
    }

    @Transactional
    public StockMovement putaway(InventoryItem item, int quantity, Long fromLocationId, Long toLocationId,
                                 String lotNumber, List<String> serialNumbers, String notes, Long performedBy) {
        if (quantity <= 0) throw new InventoryException("Putaway quantity must be positive");
        if (fromLocationId.equals(toLocationId)) {
            throw new InventoryException("Putaway from and to location must differ");
        }
        if (TrackingModes.isTracked(item.getTrackingMode())) {
            lotSerialService.relocate(item, quantity, fromLocationId, toLocationId, lotNumber, serialNumbers);
        }
        apply(item, MovementType.PUTAWAY.name(), -quantity, 0, null,
            notes != null ? notes : "Putaway out", fromLocationId, performedBy,
            ReferenceType.TRANSFER.name(), null, lotNumber, serialNumbers, null, false);
        return apply(item, MovementType.PUTAWAY.name(), quantity, 0, null,
            notes != null ? notes : "Putaway in", toLocationId, performedBy,
            ReferenceType.TRANSFER.name(), null, lotNumber, serialNumbers, null, false);
    }

    @Transactional
    public StockMovement processReturn(InventoryItem item, int quantity, String reasonCode, String notes,
                                       Long locationId, Long performedBy, Long returnId,
                                       String lotNumber, String serialNumber) {
        if (quantity <= 0) throw new InventoryException("Return quantity must be positive");
        List<String> serials = serialNumber != null && !serialNumber.isBlank()
            ? List.of(serialNumber) : null;
        StockMovement movement = apply(item, MovementType.RETURN.name(), quantity, 0, reasonCode,
            notes != null ? notes : "Customer / RMA return",
            locationId, performedBy, ReferenceType.RETURN.name(), returnId, lotNumber, serials, null, false);
        if (TrackingModes.isTracked(item.getTrackingMode())) {
            lotSerialService.recordReceipt(item, quantity, locationId, lotNumber, serials,
                null, ReferenceType.RETURN.name(), returnId);
        }
        return movement;
    }

    private StockMovement apply(InventoryItem item, String movementType, int onHandDelta, int reservedDelta,
                                String reasonCode, String notes, Long locationId, Long performedBy,
                                String referenceType, Long referenceId, String lotNumber,
                                List<String> serialNumbers, BigDecimal unitCost, boolean consumeTracking) {
        Long tenantId = item.getTenantId() != null ? item.getTenantId() : TenantContext.getCurrentTenant();
        TenantInventoryConfig config = configService.getOrCreate(tenantId);
        boolean allowNegative = config.isAllowNegativeStock();

        String effectiveLot = lotNumber;
        if (consumeTracking && onHandDelta < 0 && TrackingModes.isTracked(item.getTrackingMode())) {
            effectiveLot = lotSerialService.consumeOutbound(
                item, Math.abs(onHandDelta), locationId, lotNumber, serialNumbers);
        }

        StockPositionService.PositionDeltaResult delta =
            positionService.apply(item, locationId, onHandDelta, reservedDelta, allowNegative);

        StockMovement movement = new StockMovement();
        movement.setTenantId(tenantId);
        movement.setItemId(item.getId());
        movement.setItemCode(item.getItemCode());
        movement.setLocationId(delta.locationId());
        movement.setMovementType(movementType);
        movement.setQuantityDelta(onHandDelta != 0 ? onHandDelta : reservedDelta);
        movement.setQuantityBefore(delta.onHandBefore());
        movement.setQuantityAfter(delta.onHandAfter());
        movement.setReservedBefore(delta.reservedBefore());
        movement.setReservedAfter(delta.reservedAfter());
        movement.setReferenceType(referenceType);
        movement.setReferenceId(referenceId);
        movement.setReasonCode(reasonCode);
        movement.setNotes(notes);
        movement.setPerformedBy(performedBy);
        movement.setLotNumber(effectiveLot);
        if (serialNumbers != null && !serialNumbers.isEmpty()) {
            movement.setSerialNumber(String.join(",", serialNumbers));
        }
        StockMovement saved = movementRepository.save(movement);

        if (MovementType.RECEIPT.name().equals(movementType) && unitCost != null && onHandDelta > 0) {
            valuationService.recordReceiptCost(item, onHandDelta, unitCost, saved);
            saved = movementRepository.save(saved);
        } else if ((MovementType.ISSUE.name().equals(movementType) || MovementType.PICK.name().equals(movementType))
                && onHandDelta < 0) {
            valuationService.recordIssueCost(item, Math.abs(onHandDelta), saved);
            saved = movementRepository.save(saved);
        }

        log.info("Movement {} for {} @loc {}: onHand {}→{}, reserved {}→{}",
            movementType, item.getItemCode(), delta.locationId(),
            delta.onHandBefore(), delta.onHandAfter(), delta.reservedBefore(), delta.reservedAfter());
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<StockMovement> listMovements(int page, int size, String itemCode) {
        Long tenantId = TenantContext.requireCurrentTenant();
        PageRequest pr = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (itemCode != null && !itemCode.isBlank()) {
            return movementRepository.findByTenantIdAndItemCode(tenantId, itemCode.trim())
                .stream()
                .skip((long) page * size)
                .limit(size)
                .collect(java.util.stream.Collectors.collectingAndThen(
                    java.util.stream.Collectors.toList(),
                    list -> new org.springframework.data.domain.PageImpl<>(list, pr,
                        movementRepository.findByTenantIdAndItemCode(tenantId, itemCode.trim()).size())
                ));
        }
        return movementRepository.findByTenantId(tenantId, pr);
    }
}
