package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.LotStatus;
import com.procurement.inventoryservice.domain.SerialStatus;
import com.procurement.inventoryservice.domain.TrackingModes;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.LotBatch;
import com.procurement.inventoryservice.entity.SerialNumber;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.LotBatchRepository;
import com.procurement.inventoryservice.repository.SerialNumberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Lot / serial tracking side-effects. Stock quantities live in {@link StockPositionService};
 * this service keeps identity-level inventory consistent with those movements.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LotSerialService {

    private final LotBatchRepository lotBatchRepository;
    private final SerialNumberRepository serialNumberRepository;

    @Transactional
    public void recordReceipt(InventoryItem item, int quantity, Long locationId, String lotNumber,
                              List<String> serialNumbers, String referenceType, Long referenceId) {
        recordReceipt(item, quantity, locationId, lotNumber, serialNumbers, null, referenceType, referenceId);
    }

    @Transactional
    public void recordReceipt(InventoryItem item, int quantity, Long locationId, String lotNumber,
                              List<String> serialNumbers, LocalDate expiryDate,
                              String referenceType, Long referenceId) {
        recordReceipt(item, quantity, locationId, lotNumber, serialNumbers, expiryDate,
            referenceType, referenceId, false);
    }

    @Transactional
    public void recordReceipt(InventoryItem item, int quantity, Long locationId, String lotNumber,
                              List<String> serialNumbers, LocalDate expiryDate,
                              String referenceType, Long referenceId, boolean quarantine) {
        if (quantity <= 0) return;
        Long locId = requireLocation(locationId, item);

        if (TrackingModes.isLot(item.getTrackingMode())) {
            if (lotNumber == null || lotNumber.isBlank()) {
                throw new InventoryException("Lot number is required for lot-tracked item " + item.getItemCode());
            }
            LotBatch lot = findOrCreateLot(item, locId, lotNumber.trim(), expiryDate);
            if (expiryDate != null) lot.setExpiryDate(expiryDate);
            lot.setQuantity((lot.getQuantity() != null ? lot.getQuantity() : 0) + quantity);
            if (expiryDate != null && expiryDate.isBefore(LocalDate.now())) {
                lot.setStatus(LotStatus.EXPIRED.name());
            } else if (quarantine) {
                lot.setStatus(LotStatus.QUARANTINE.name());
            } else if (!LotStatus.QUARANTINE.name().equals(lot.getStatus())
                    && !LotStatus.HOLD.name().equals(lot.getStatus())
                    && !LotStatus.RECALLED.name().equals(lot.getStatus())
                    && !LotStatus.EXPIRED.name().equals(lot.getStatus())) {
                lot.setStatus(LotStatus.ACTIVE.name());
            }
            lotBatchRepository.save(lot);
        }

        if (TrackingModes.isSerial(item.getTrackingMode())) {
            if (serialNumbers == null || serialNumbers.isEmpty()) {
                throw new InventoryException("Serial numbers are required for serial-tracked item " + item.getItemCode());
            }
            if (serialNumbers.size() != quantity) {
                throw new InventoryException("Expected " + quantity + " serial(s) for " + item.getItemCode()
                    + ", got " + serialNumbers.size());
            }
            for (String serial : serialNumbers) {
                if (serial == null || serial.isBlank()) {
                    throw new InventoryException("Blank serial is not allowed");
                }
                String trimmed = serial.trim();
                if (serialNumberRepository.findByTenantIdAndSerial(item.getTenantId(), trimmed).isPresent()) {
                    throw new InventoryException("Serial already exists: " + trimmed);
                }
                SerialNumber sn = new SerialNumber();
                sn.setTenantId(item.getTenantId());
                sn.setItemId(item.getId());
                sn.setItemCode(item.getItemCode());
                sn.setLocationId(locId);
                sn.setSerial(trimmed);
                sn.setStatus(quarantine ? SerialStatus.QUARANTINE.name() : SerialStatus.IN_STOCK.name());
                sn.setReferenceType(referenceType);
                sn.setReferenceId(referenceId);
                serialNumberRepository.save(sn);
            }
        }
    }

    /**
     * Consume identity stock for outbound movements (issue / pick / transfer ship).
     * FEFO when lot-tracked and lotNumber is omitted.
     *
     * @param transferMove when true, serials become IN_TRANSIT instead of ISSUED
     */
    @Transactional
    public String consumeOutbound(InventoryItem item, int quantity, Long locationId,
                                  String lotNumber, List<String> serialNumbers, boolean transferMove) {
        if (quantity <= 0 || !TrackingModes.isTracked(item.getTrackingMode())) {
            return lotNumber;
        }
        Long locId = requireLocation(locationId, item);

        if (TrackingModes.isLot(item.getTrackingMode())) {
            return consumeLots(item, quantity, locId, lotNumber);
        }
        if (TrackingModes.isSerial(item.getTrackingMode())) {
            if (transferMove) {
                stageSerialsForTransfer(item, quantity, locId, serialNumbers);
            } else {
                consumeSerials(item, quantity, locId, serialNumbers);
            }
        }
        return lotNumber;
    }

    @Transactional
    public String consumeOutbound(InventoryItem item, int quantity, Long locationId,
                                  String lotNumber, List<String> serialNumbers) {
        return consumeOutbound(item, quantity, locationId, lotNumber, serialNumbers, false);
    }

    /** Arrive serials that were staged IN_TRANSIT onto a destination location. */
    @Transactional
    public void completeSerialTransfer(InventoryItem item, int quantity, Long toLocationId,
                                       List<String> serialNumbers) {
        if (!TrackingModes.isSerial(item.getTrackingMode()) || quantity <= 0) return;
        List<SerialNumber> serials;
        if (serialNumbers != null && !serialNumbers.isEmpty()) {
            serials = new ArrayList<>();
            for (String raw : serialNumbers) {
                SerialNumber sn = serialNumberRepository
                    .findByTenantIdAndSerial(item.getTenantId(), raw.trim())
                    .orElseThrow(() -> new InventoryException("Serial not found: " + raw));
                if (!SerialStatus.IN_TRANSIT.name().equals(sn.getStatus())) {
                    throw new InventoryException("Serial " + raw + " is not in transit");
                }
                serials.add(sn);
            }
        } else {
            serials = serialNumberRepository.findByTenantIdAndItemId(item.getTenantId(), item.getId()).stream()
                .filter(s -> SerialStatus.IN_TRANSIT.name().equals(s.getStatus()))
                .limit(quantity)
                .toList();
            if (serials.size() < quantity) {
                throw new InventoryException("Not enough in-transit serials for " + item.getItemCode());
            }
        }
        for (SerialNumber sn : serials) {
            sn.setLocationId(toLocationId);
            sn.setStatus(SerialStatus.IN_STOCK.name());
            serialNumberRepository.save(sn);
        }
    }

    private void stageSerialsForTransfer(InventoryItem item, int quantity, Long locationId,
                                         List<String> serialNumbers) {
        if (serialNumbers == null || serialNumbers.isEmpty()) {
            throw new InventoryException("Serial numbers are required when shipping "
                + item.getItemCode() + " (need " + quantity + ")");
        }
        List<SerialNumber> serials = resolveInStockSerials(item, locationId, quantity, serialNumbers);
        for (SerialNumber sn : serials) {
            sn.setStatus(SerialStatus.IN_TRANSIT.name());
            sn.setLocationId(null);
            serialNumberRepository.save(sn);
        }
    }

    /**
     * Move lot/serial identity from one location to another (putaway / transfer receive side).
     */
    @Transactional
    public void relocate(InventoryItem item, int quantity, Long fromLocationId, Long toLocationId,
                         String lotNumber, List<String> serialNumbers) {
        if (quantity <= 0 || !TrackingModes.isTracked(item.getTrackingMode())) return;
        if (Objects.equals(fromLocationId, toLocationId)) return;

        if (TrackingModes.isLot(item.getTrackingMode())) {
            if (lotNumber == null || lotNumber.isBlank()) {
                throw new InventoryException("Lot number is required for putaway/relocate of "
                    + item.getItemCode());
            }
            String usedLot = consumeLots(item, quantity, fromLocationId, lotNumber);
            LotBatch source = lotBatchRepository
                .findByTenantIdAndItemIdAndLotNumberAndLocationId(
                    item.getTenantId(), item.getId(), usedLot, fromLocationId)
                .orElse(null);
            LocalDate expiry = source != null ? source.getExpiryDate() : null;
            String priorStatus = source != null ? source.getStatus() : LotStatus.ACTIVE.name();
            LotBatch dest = findOrCreateLot(item, toLocationId, usedLot, expiry);
            if (expiry != null && dest.getExpiryDate() == null) dest.setExpiryDate(expiry);
            dest.setQuantity((dest.getQuantity() != null ? dest.getQuantity() : 0) + quantity);
            // Preserve quarantine/hold across putaway
            if (LotStatus.QUARANTINE.name().equals(priorStatus)
                    || LotStatus.HOLD.name().equals(priorStatus)
                    || LotStatus.RECALLED.name().equals(priorStatus)) {
                dest.setStatus(priorStatus);
            } else {
                dest.setStatus(LotStatus.ACTIVE.name());
            }
            lotBatchRepository.save(dest);
        }

        if (TrackingModes.isSerial(item.getTrackingMode())) {
            List<SerialNumber> serials = resolveInStockSerials(item, fromLocationId, quantity, serialNumbers);
            for (SerialNumber sn : serials) {
                sn.setLocationId(toLocationId);
                serialNumberRepository.save(sn);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<LotBatch> listLots(Long tenantId, Long itemId) {
        if (itemId != null) {
            return lotBatchRepository.findByTenantIdAndItemId(tenantId, itemId);
        }
        return lotBatchRepository.findByTenantId(tenantId);
    }

    @Transactional(readOnly = true)
    public List<LotBatch> listExpiring(Long tenantId, int withinDays) {
        LocalDate cutoff = LocalDate.now().plusDays(withinDays);
        return lotBatchRepository.findByTenantId(tenantId).stream()
            .filter(l -> l.getExpiryDate() != null && !l.getExpiryDate().isAfter(cutoff))
            .filter(l -> LotStatus.ACTIVE.name().equals(l.getStatus()))
            .filter(l -> l.getQuantity() != null && l.getQuantity() > 0)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<SerialNumber> listSerials(Long tenantId, Long itemId, String status, Long locationId) {
        List<SerialNumber> base;
        if (itemId != null) {
            base = serialNumberRepository.findByTenantIdAndItemId(tenantId, itemId);
        } else if (status != null && !status.isBlank()) {
            base = serialNumberRepository.findByTenantIdAndStatus(tenantId, status.trim().toUpperCase());
        } else {
            base = serialNumberRepository.findByTenantId(tenantId);
        }
        return base.stream()
            .filter(s -> status == null || status.isBlank()
                || status.trim().equalsIgnoreCase(s.getStatus()))
            .filter(s -> locationId == null || locationId.equals(s.getLocationId()))
            .toList();
    }

    @Transactional
    public LotBatch updateLotStatus(Long tenantId, Long lotId, String status) {
        LotBatch lot = lotBatchRepository.findById(lotId)
            .orElseThrow(() -> new InventoryException("Lot not found: " + lotId));
        if (!tenantId.equals(lot.getTenantId())) {
            throw new InventoryException("Lot not found: " + lotId);
        }
        String normalized = status.trim().toUpperCase();
        try {
            LotStatus.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            throw new InventoryException("Invalid lot status: " + status);
        }
        lot.setStatus(normalized);
        return lotBatchRepository.save(lot);
    }

    @Transactional
    public SerialNumber updateSerialStatus(Long tenantId, Long serialId, String status) {
        SerialNumber sn = serialNumberRepository.findById(serialId)
            .orElseThrow(() -> new InventoryException("Serial not found: " + serialId));
        if (!tenantId.equals(sn.getTenantId())) {
            throw new InventoryException("Serial not found: " + serialId);
        }
        String normalized = status.trim().toUpperCase();
        try {
            SerialStatus.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            throw new InventoryException("Invalid serial status: " + status);
        }
        sn.setStatus(normalized);
        return serialNumberRepository.save(sn);
    }

    /** Mark all lot rows for a lot number as RECALLED across locations. */
    @Transactional
    public List<LotBatch> recallLot(Long tenantId, String lotNumber) {
        if (lotNumber == null || lotNumber.isBlank()) {
            throw new InventoryException("lotNumber is required");
        }
        List<LotBatch> lots = lotBatchRepository.findByTenantIdAndLotNumber(tenantId, lotNumber.trim());
        for (LotBatch lot : lots) {
            lot.setStatus(LotStatus.RECALLED.name());
            lotBatchRepository.save(lot);
        }
        return lots;
    }

    @Transactional
    public SerialNumber recallSerial(Long tenantId, String serial) {
        SerialNumber sn = serialNumberRepository.findByTenantIdAndSerial(tenantId, serial.trim())
            .orElseThrow(() -> new InventoryException("Serial not found: " + serial));
        sn.setStatus(SerialStatus.RECALLED.name());
        return serialNumberRepository.save(sn);
    }

    /** Proactively mark ACTIVE lots past expiry as EXPIRED (scheduled). */
    @Transactional
    public int applyExpiryHolds(Long tenantId) {
        LocalDate today = LocalDate.now();
        int count = 0;
        List<LotBatch> lots = tenantId != null
            ? lotBatchRepository.findByTenantId(tenantId)
            : lotBatchRepository.findAll();
        for (LotBatch lot : lots) {
            if (!LotStatus.ACTIVE.name().equals(lot.getStatus())) continue;
            if (lot.getExpiryDate() == null || !lot.getExpiryDate().isBefore(today)) continue;
            if (lot.getQuantity() == null || lot.getQuantity() <= 0) continue;
            lot.setStatus(LotStatus.EXPIRED.name());
            lotBatchRepository.save(lot);
            count++;
        }
        return count;
    }

    /** Set lot on-hand quantity to counted value (cycle count reconciliation). */
    @Transactional
    public void reconcileLotQuantity(InventoryItem item, Long locationId, String lotNumber, int countedQty) {
        if (!TrackingModes.isLot(item.getTrackingMode())) return;
        Long locId = requireLocation(locationId, item);
        LotBatch lot = lotBatchRepository
            .findByTenantIdAndItemIdAndLotNumberAndLocationId(
                item.getTenantId(), item.getId(), lotNumber.trim(), locId)
            .orElseGet(() -> findOrCreateLot(item, locId, lotNumber.trim(), null));
        lot.setQuantity(Math.max(0, countedQty));
        if (lot.getQuantity() == 0) {
            lot.setStatus(LotStatus.DEPLETED.name());
        } else if (LotStatus.DEPLETED.name().equals(lot.getStatus())) {
            lot.setStatus(LotStatus.ACTIVE.name());
        }
        lotBatchRepository.save(lot);
    }

    private String consumeLots(InventoryItem item, int quantity, Long locationId, String lotNumber) {
        int remaining = quantity;
        List<LotBatch> candidates = new ArrayList<>();

        if (lotNumber != null && !lotNumber.isBlank()) {
            LotBatch lot = lotBatchRepository
                .findByTenantIdAndItemIdAndLotNumberAndLocationId(
                    item.getTenantId(), item.getId(), lotNumber.trim(), locationId)
                .orElseThrow(() -> new InventoryException(
                    "Lot " + lotNumber + " not found for " + item.getItemCode() + " at location " + locationId));
            assertLotIssuable(lot);
            candidates.add(lot);
        } else {
            // FEFO: earliest expiry first; null expiry last; then receivedDate
            candidates.addAll(lotBatchRepository.findByTenantIdAndItemId(item.getTenantId(), item.getId()).stream()
                .filter(l -> locationId.equals(l.getLocationId()))
                .filter(l -> LotStatus.ACTIVE.name().equals(l.getStatus()))
                .filter(l -> l.getQuantity() != null && l.getQuantity() > 0)
                .filter(l -> l.getExpiryDate() == null || !l.getExpiryDate().isBefore(LocalDate.now()))
                .sorted(Comparator
                    .comparing((LotBatch l) -> l.getExpiryDate() == null)
                    .thenComparing(l -> l.getExpiryDate() != null ? l.getExpiryDate() : LocalDate.MAX)
                    .thenComparing(l -> l.getReceivedDate() != null ? l.getReceivedDate() : LocalDate.MAX))
                .toList());
        }

        if (candidates.isEmpty()) {
            throw new InventoryException("No active lot available for " + item.getItemCode()
                + " at location " + locationId);
        }

        String firstLot = null;
        for (LotBatch lot : candidates) {
            if (remaining <= 0) break;
            int available = lot.getQuantity() != null ? lot.getQuantity() : 0;
            if (available <= 0) continue;
            int take = Math.min(available, remaining);
            lot.setQuantity(available - take);
            if (lot.getQuantity() == 0) {
                lot.setStatus(LotStatus.DEPLETED.name());
            }
            lotBatchRepository.save(lot);
            if (firstLot == null) firstLot = lot.getLotNumber();
            remaining -= take;
            log.info("Consumed {} from lot {} for {} @loc {}", take, lot.getLotNumber(),
                item.getItemCode(), locationId);
        }

        if (remaining > 0) {
            throw new InventoryException("Insufficient lot quantity for " + item.getItemCode()
                + ": short by " + remaining);
        }
        return firstLot;
    }

    private void consumeSerials(InventoryItem item, int quantity, Long locationId, List<String> serialNumbers) {
        List<SerialNumber> serials = resolveInStockSerials(item, locationId, quantity, serialNumbers);
        for (SerialNumber sn : serials) {
            sn.setStatus(SerialStatus.ISSUED.name());
            serialNumberRepository.save(sn);
        }
    }

    private List<SerialNumber> resolveInStockSerials(InventoryItem item, Long locationId, int quantity,
                                                     List<String> serialNumbers) {
        if (serialNumbers == null || serialNumbers.isEmpty()) {
            throw new InventoryException("Serial numbers are required when issuing "
                + item.getItemCode() + " (need " + quantity + ")");
        }
        if (serialNumbers.size() != quantity) {
            throw new InventoryException("Expected " + quantity + " serial(s), got " + serialNumbers.size());
        }
        List<SerialNumber> resolved = new ArrayList<>();
        for (String raw : serialNumbers) {
            if (raw == null || raw.isBlank()) {
                throw new InventoryException("Blank serial is not allowed");
            }
            SerialNumber sn = serialNumberRepository
                .findByTenantIdAndSerial(item.getTenantId(), raw.trim())
                .orElseThrow(() -> new InventoryException("Serial not found: " + raw));
            if (!item.getId().equals(sn.getItemId())) {
                throw new InventoryException("Serial " + raw + " does not belong to " + item.getItemCode());
            }
            if (!SerialStatus.IN_STOCK.name().equals(sn.getStatus())) {
                throw new InventoryException("Serial " + raw + " is not in stock (" + sn.getStatus() + ")");
            }
            if (locationId != null && sn.getLocationId() != null && !locationId.equals(sn.getLocationId())) {
                throw new InventoryException("Serial " + raw + " is not at location " + locationId);
            }
            resolved.add(sn);
        }
        return resolved;
    }

    private LotBatch findOrCreateLot(InventoryItem item, Long locationId, String lotNumber, LocalDate expiryDate) {
        return lotBatchRepository
            .findByTenantIdAndItemIdAndLotNumberAndLocationId(
                item.getTenantId(), item.getId(), lotNumber, locationId)
            .orElseGet(() -> {
                LotBatch created = new LotBatch();
                created.setTenantId(item.getTenantId());
                created.setItemId(item.getId());
                created.setItemCode(item.getItemCode());
                created.setLocationId(locationId);
                created.setLotNumber(lotNumber);
                created.setQuantity(0);
                created.setReceivedDate(LocalDate.now());
                created.setExpiryDate(expiryDate);
                created.setStatus(LotStatus.ACTIVE.name());
                return created;
            });
    }

    private void assertLotIssuable(LotBatch lot) {
        if (LotStatus.QUARANTINE.name().equals(lot.getStatus())) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " is in quarantine");
        }
        if (LotStatus.HOLD.name().equals(lot.getStatus())) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " is on hold");
        }
        if (LotStatus.RECALLED.name().equals(lot.getStatus())) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " has been recalled");
        }
        if (LotStatus.EXPIRED.name().equals(lot.getStatus())) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " is expired");
        }
        if (LotStatus.DEPLETED.name().equals(lot.getStatus())
                || lot.getQuantity() == null || lot.getQuantity() <= 0) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " has no remaining quantity");
        }
        if (lot.getExpiryDate() != null && lot.getExpiryDate().isBefore(LocalDate.now())) {
            lot.setStatus(LotStatus.EXPIRED.name());
            lotBatchRepository.save(lot);
            throw new InventoryException("Lot " + lot.getLotNumber() + " is expired");
        }
        if (!LotStatus.ACTIVE.name().equals(lot.getStatus())) {
            throw new InventoryException("Lot " + lot.getLotNumber() + " is not active (" + lot.getStatus() + ")");
        }
    }

    private Long requireLocation(Long locationId, InventoryItem item) {
        Long locId = locationId != null ? locationId : item.getLocationId();
        if (locId == null) {
            throw new InventoryException("Location is required for tracked item " + item.getItemCode());
        }
        return locId;
    }
}
