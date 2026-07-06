package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.PackStatus;
import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.domain.WaveStatus;
import com.procurement.inventoryservice.dto.PackLineConfirmRequest;
import com.procurement.inventoryservice.dto.PackShipRequest;
import com.procurement.inventoryservice.dto.PutawaySuggestionResponse;
import com.procurement.inventoryservice.dto.WaveRequest;
import com.procurement.inventoryservice.entity.*;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.*;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Directed putaway suggestions, pick waves, and pack orders (WMS depth MVP).
 */
@Service
@RequiredArgsConstructor
public class WarehouseDepthService {

    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final StockPositionService positionService;
    private final MovementService movementService;
    private final PickWaveRepository waveRepository;
    private final PickWaveLineRepository waveLineRepository;
    private final PackOrderRepository packRepository;
    private final PackOrderLineRepository packLineRepository;
    private final LocationService locationService;
    private final HandlingUnitService handlingUnitService;

    @Transactional(readOnly = true)
    public PutawaySuggestionResponse suggestPutaway(String itemCode) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findByTenantIdAndItemCode(tenantId, itemCode.trim())
            .orElseThrow(() -> new InventoryException("Item not found: " + itemCode));

        List<PutawaySuggestionResponse.Candidate> candidates = new ArrayList<>();
        positionService.listByItem(item.getId()).stream()
            .filter(p -> p.getOnHand() != null && p.getOnHand() > 0)
            .sorted(Comparator.comparingInt(p -> -(p.getOnHand() != null ? p.getOnHand() : 0)))
            .forEach(p -> {
                Location loc = locationRepository.findById(p.getLocationId()).orElse(null);
                if (loc == null || !loc.isActive()) return;
                if ("VIRTUAL".equalsIgnoreCase(loc.getType()) || "STAGING".equalsIgnoreCase(loc.getCode())) return;
                candidates.add(PutawaySuggestionResponse.Candidate.builder()
                    .locationId(loc.getId())
                    .code(loc.getCode())
                    .name(loc.getName())
                    .onHand(p.getOnHand())
                    .build());
            });

        String strategy;
        Long suggestedId = null;
        String suggestedCode = null;
        String suggestedName = null;

        if (!candidates.isEmpty()) {
            strategy = "EXISTING_POSITION";
            PutawaySuggestionResponse.Candidate top = candidates.get(0);
            suggestedId = top.getLocationId();
            suggestedCode = top.getCode();
            suggestedName = top.getName();
        } else if (item.getLocationId() != null) {
            strategy = "ITEM_DEFAULT";
            Location loc = locationRepository.findById(item.getLocationId()).orElse(null);
            if (loc != null) {
                suggestedId = loc.getId();
                suggestedCode = loc.getCode();
                suggestedName = loc.getName();
            }
        } else {
            strategy = "MAIN_WAREHOUSE";
            Location main = locationService.ensureDefaultWarehouse(tenantId);
            suggestedId = main.getId();
            suggestedCode = main.getCode();
            suggestedName = main.getName();
        }

        return PutawaySuggestionResponse.builder()
            .itemId(item.getId())
            .itemCode(item.getItemCode())
            .suggestedLocationId(suggestedId)
            .suggestedLocationCode(suggestedCode)
            .suggestedLocationName(suggestedName)
            .strategy(strategy)
            .candidates(candidates)
            .build();
    }

    @Transactional
    public PickWave createWave(WaveRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        PickWave wave = new PickWave();
        wave.setTenantId(tenantId);
        wave.setWaveNumber("WAV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        wave.setStatus(WaveStatus.OPEN.name());
        wave.setFromLocationId(request.getFromLocationId());
        wave.setNotes(request.getNotes());
        wave.setCreatedBy(userId);
        wave = waveRepository.save(wave);

        for (WaveRequest.WaveLineRequest lineReq : request.getLines()) {
            InventoryItem item = inventoryRepository
                .findByTenantIdAndItemCode(tenantId, lineReq.getItemCode().trim())
                .orElseThrow(() -> new InventoryException("Item not found: " + lineReq.getItemCode()));
            PickWaveLine line = new PickWaveLine();
            line.setTenantId(tenantId);
            line.setWaveId(wave.getId());
            line.setItemId(item.getId());
            line.setItemCode(item.getItemCode());
            line.setQuantity(lineReq.getQuantity());
            line.setLocationId(lineReq.getLocationId() != null
                ? lineReq.getLocationId()
                : (request.getFromLocationId() != null ? request.getFromLocationId() : item.getLocationId()));
            line.setPicked(false);
            waveLineRepository.save(line);
        }
        return wave;
    }

    @Transactional(readOnly = true)
    public List<PickWave> listWaves() {
        return waveRepository.findByTenantIdOrderByCreatedAtDesc(TenantContext.requireCurrentTenant());
    }

    @Transactional(readOnly = true)
    public List<PickWaveLine> waveLines(Long waveId) {
        requireWave(waveId);
        return sortByPickPath(waveLineRepository.findByWaveId(waveId));
    }

    @Transactional
    public PickWave executeWave(Long waveId, Long userId) {
        PickWave wave = requireWave(waveId);
        if (!WaveStatus.OPEN.name().equals(wave.getStatus())
            && !WaveStatus.PICKING.name().equals(wave.getStatus())) {
            throw new InventoryException("Wave cannot be picked in status " + wave.getStatus());
        }
        wave.setStatus(WaveStatus.PICKING.name());
        waveRepository.save(wave);

        for (PickWaveLine line : sortByPickPath(waveLineRepository.findByWaveId(waveId))) {
            if (line.isPicked()) continue;
            InventoryItem item = inventoryRepository.findById(line.getItemId())
                .orElseThrow(() -> new InventoryException("Item missing for wave line"));
            Long loc = line.getLocationId() != null ? line.getLocationId() : item.getLocationId();
            movementService.pick(item, line.getQuantity(), loc, "Wave " + wave.getWaveNumber(),
                userId, ReferenceType.WAVE.name(), wave.getId(), null, null);
            line.setPicked(true);
            waveLineRepository.save(line);
        }

        wave.setStatus(WaveStatus.COMPLETED.name());
        wave.setCompletedAt(LocalDateTime.now());
        return waveRepository.save(wave);
    }

    @Transactional
    public PickWave cancelWave(Long waveId) {
        PickWave wave = requireWave(waveId);
        if (!WaveStatus.OPEN.name().equals(wave.getStatus())) {
            throw new InventoryException("Only OPEN waves can be cancelled");
        }
        wave.setStatus(WaveStatus.CANCELLED.name());
        return waveRepository.save(wave);
    }

    @Transactional
    public PackOrder createPackFromWave(Long waveId, Long userId) {
        PickWave wave = requireWave(waveId);
        if (!WaveStatus.COMPLETED.name().equals(wave.getStatus())) {
            throw new InventoryException("Pack requires a COMPLETED wave");
        }
        Long tenantId = wave.getTenantId();
        PackOrder pack = new PackOrder();
        pack.setTenantId(tenantId);
        pack.setPackNumber("PKG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        pack.setStatus(PackStatus.OPEN.name());
        pack.setWaveId(waveId);
        pack.setCreatedBy(userId);
        pack = packRepository.save(pack);

        for (PickWaveLine wl : waveLineRepository.findByWaveId(waveId)) {
            PackOrderLine pl = new PackOrderLine();
            pl.setTenantId(tenantId);
            pl.setPackId(pack.getId());
            pl.setItemId(wl.getItemId());
            pl.setItemCode(wl.getItemCode());
            pl.setQuantity(wl.getQuantity());
            pl.setPacked(false);
            packLineRepository.save(pl);
        }
        return pack;
    }

    @Transactional(readOnly = true)
    public List<PackOrder> listPacks() {
        return packRepository.findByTenantIdOrderByCreatedAtDesc(TenantContext.requireCurrentTenant());
    }

    @Transactional(readOnly = true)
    public List<PackOrderLine> packLines(Long packId) {
        requirePack(packId);
        return packLineRepository.findByPackId(packId);
    }

    /**
     * Confirm one pack line by id or by scanning item code / barcode.
     * When all lines are packed, pack status advances to PACKED.
     */
    @Transactional
    public PackOrder confirmPackLine(Long packId, PackLineConfirmRequest request) {
        PackOrder pack = requirePack(packId);
        if (!PackStatus.OPEN.name().equals(pack.getStatus())) {
            throw new InventoryException("Only OPEN packs accept line confirmation");
        }
        List<PackOrderLine> lines = packLineRepository.findByPackId(packId);
        PackOrderLine target = null;
        if (request.getLineId() != null) {
            target = lines.stream()
                .filter(l -> l.getId().equals(request.getLineId()))
                .findFirst()
                .orElseThrow(() -> new InventoryException("Pack line not found: " + request.getLineId()));
        } else {
            String code = request.getItemCode();
            if ((code == null || code.isBlank()) && request.getBarcode() != null && !request.getBarcode().isBlank()) {
                InventoryItem byBarcode = inventoryRepository
                    .findByTenantIdAndBarcode(pack.getTenantId(), request.getBarcode().trim())
                    .orElse(null);
                if (byBarcode != null) {
                    code = byBarcode.getItemCode();
                } else {
                    code = request.getBarcode().trim();
                }
            }
            if (code == null || code.isBlank()) {
                throw new InventoryException("lineId or itemCode/barcode is required");
            }
            String finalCode = code.trim();
            target = lines.stream()
                .filter(l -> !l.isPacked())
                .filter(l -> l.getItemCode().equalsIgnoreCase(finalCode))
                .findFirst()
                .orElseThrow(() -> new InventoryException("No open pack line for item " + finalCode));
        }
        if (target.isPacked()) {
            throw new InventoryException("Line already packed");
        }
        int expected = target.getQuantity() != null ? target.getQuantity() : 0;
        int already = target.getPackedQuantity() != null ? target.getPackedQuantity() : 0;
        int delta = request.getQuantity() != null ? request.getQuantity() : (expected - already);
        if (delta <= 0) {
            throw new InventoryException("Confirm quantity must be positive");
        }
        int next = already + delta;
        if (next > expected) {
            throw new InventoryException("Packed qty " + next + " exceeds expected " + expected
                + " for " + target.getItemCode());
        }
        target.setPackedQuantity(next);
        if (next == expected) {
            target.setPacked(true);
        }
        packLineRepository.save(target);

        boolean allPacked = packLineRepository.findByPackId(packId).stream().allMatch(PackOrderLine::isPacked);
        if (allPacked) {
            pack.setStatus(PackStatus.PACKED.name());
            pack.setPackedAt(LocalDateTime.now());
            return packRepository.save(pack);
        }
        return pack;
    }

    @Transactional
    public PackOrder markPacked(Long packId) {
        PackOrder pack = requirePack(packId);
        if (!PackStatus.OPEN.name().equals(pack.getStatus())) {
            throw new InventoryException("Only OPEN packs can be marked packed");
        }
        for (PackOrderLine line : packLineRepository.findByPackId(packId)) {
            line.setPacked(true);
            line.setPackedQuantity(line.getQuantity());
            packLineRepository.save(line);
        }
        pack.setStatus(PackStatus.PACKED.name());
        pack.setPackedAt(LocalDateTime.now());
        return packRepository.save(pack);
    }

    /**
     * Ship a packed order: carrier/HU labels always; stock issue only when pack was not
     * already fulfilled by a pick wave (wave execute already reduced on-hand).
     */
    @Transactional
    public PackOrder shipPack(Long packId, PackShipRequest request, Long userId) {
        PackOrder pack = requirePack(packId);
        if (!PackStatus.PACKED.name().equals(pack.getStatus())) {
            throw new InventoryException("Only PACKED packs can be shipped");
        }
        PackShipRequest req = request != null ? request : new PackShipRequest();
        boolean alreadyPicked = pack.getWaveId() != null;
        if (!alreadyPicked) {
            for (PackOrderLine line : packLineRepository.findByPackId(packId)) {
                InventoryItem item = inventoryRepository.findById(line.getItemId())
                    .orElseThrow(() -> new InventoryException("Item missing for pack line"));
                Long loc = req.getFromLocationId() != null ? req.getFromLocationId() : item.getLocationId();
                int qty = line.getQuantity() != null ? line.getQuantity() : 0;
                if (qty > 0) {
                    movementService.issue(item, qty, "SHIP",
                        "Ship pack " + pack.getPackNumber(),
                        loc, userId, ReferenceType.PACK.name(), pack.getId(), null, null);
                }
            }
        }
        if (req.getCarrierCode() != null) pack.setCarrierCode(req.getCarrierCode());
        if (req.getTrackingNumber() != null) pack.setTrackingNumber(req.getTrackingNumber());
        if (req.getHandlingUnitId() != null) {
            pack.setHandlingUnitId(req.getHandlingUnitId());
            handlingUnitService.ship(req.getHandlingUnitId(), req.getCarrierCode(), req.getTrackingNumber());
        } else {
            handlingUnitService.shipForPack(packId, req.getCarrierCode(), req.getTrackingNumber());
        }
        pack.setStatus(PackStatus.SHIPPED.name());
        pack.setShippedAt(LocalDateTime.now());
        return packRepository.save(pack);
    }

    private List<PickWaveLine> sortByPickPath(List<PickWaveLine> lines) {
        return lines.stream()
            .sorted(Comparator
                .comparing((PickWaveLine l) -> pickSequenceOf(l.getLocationId()),
                    Comparator.nullsLast(Integer::compareTo))
                .thenComparing(l -> aisleOf(l.getLocationId()), Comparator.nullsLast(String::compareTo))
                .thenComparing(l -> bayOf(l.getLocationId()), Comparator.nullsLast(String::compareTo))
                .thenComparing(PickWaveLine::getId, Comparator.nullsLast(Long::compareTo)))
            .toList();
    }

    private Integer pickSequenceOf(Long locationId) {
        if (locationId == null) return null;
        return locationRepository.findById(locationId).map(Location::getPickSequence).orElse(null);
    }

    private String aisleOf(Long locationId) {
        if (locationId == null) return null;
        return locationRepository.findById(locationId).map(Location::getAisle).orElse(null);
    }

    private String bayOf(Long locationId) {
        if (locationId == null) return null;
        return locationRepository.findById(locationId).map(Location::getBay).orElse(null);
    }

    private PickWave requireWave(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return waveRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("Wave not found: " + id));
    }

    private PackOrder requirePack(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return packRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("Pack not found: " + id));
    }
}
