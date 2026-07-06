package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.domain.ReservationStatus;
import com.procurement.inventoryservice.dto.ReservationRequest;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockReservation;
import com.procurement.inventoryservice.event.InventoryReservedEvent;
import com.procurement.inventoryservice.event.InventoryReservedLineEvent;
import com.procurement.inventoryservice.event.PoApprovedLineListenerDTO;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.StockReservationRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationService {

    private final InventoryRepository inventoryRepository;
    private final StockReservationRepository reservationRepository;
    private final MovementService movementService;
    private final OutboxService outboxService;

    @Transactional
    public List<StockReservation> reserveForPo(Long tenantId, Long poId, List<PoApprovedLineListenerDTO> lines) {
        if (lines == null || lines.isEmpty()) {
            log.warn("po.approved for PO {} has no lines — skipping reservation", poId);
            return List.of();
        }

        List<StockReservation> created = new ArrayList<>();
        List<InventoryReservedLineEvent> reservedLines = new ArrayList<>();

        for (PoApprovedLineListenerDTO line : lines) {
            if (line.getItemCode() == null || line.getItemCode().isBlank() || line.getQuantity() == null || line.getQuantity() <= 0) {
                log.warn("Skipping PO {} line without itemCode/quantity: {}", poId, line);
                continue;
            }
            String itemCode = line.getItemCode().trim();
            List<StockReservation> existing = reservationRepository
                .findByReferenceTypeAndReferenceIdAndStatus(ReferenceType.PO.name(), poId, ReservationStatus.ACTIVE.name())
                .stream()
                .filter(r -> itemCode.equalsIgnoreCase(r.getItemCode()))
                .toList();
            if (!existing.isEmpty()) {
                log.info("ACTIVE reservation already exists for PO {} item {} — skipping", poId, itemCode);
                continue;
            }

            InventoryItem item = inventoryRepository.findByTenantIdAndItemCode(tenantId, itemCode)
                .orElse(null);
            if (item == null) {
                log.warn("Cannot reserve for PO {}: inventory item {} not found in tenant {}", poId, itemCode, tenantId);
                continue;
            }

            movementService.reserve(item, line.getQuantity(), ReferenceType.PO.name(), poId);

            StockReservation reservation = new StockReservation();
            reservation.setTenantId(tenantId);
            reservation.setItemId(item.getId());
            reservation.setItemCode(itemCode);
            reservation.setLocationId(item.getLocationId());
            reservation.setQuantity(line.getQuantity());
            reservation.setReferenceType(ReferenceType.PO.name());
            reservation.setReferenceId(poId);
            reservation.setStatus(ReservationStatus.ACTIVE.name());
            created.add(reservationRepository.save(reservation));
            reservedLines.add(InventoryReservedLineEvent.builder()
                .itemCode(itemCode)
                .quantity(line.getQuantity())
                .build());
        }

        if (!reservedLines.isEmpty()) {
            outboxService.enqueue("inventory.reserved", String.valueOf(poId), InventoryReservedEvent.builder()
                .tenantId(tenantId)
                .poId(poId)
                .lines(reservedLines)
                .build());
        }
        return created;
    }

    @Transactional
    public void fulfillOnReceive(Long tenantId, Long poId, String itemCode, int quantityReceived) {
        if (poId == null || itemCode == null || quantityReceived <= 0) return;

        List<StockReservation> active = reservationRepository
            .findByReferenceTypeAndReferenceIdAndStatus(ReferenceType.PO.name(), poId, ReservationStatus.ACTIVE.name())
            .stream()
            .filter(r -> itemCode.equalsIgnoreCase(r.getItemCode()))
            .toList();

        int remaining = quantityReceived;
        for (StockReservation reservation : active) {
            if (remaining <= 0) break;
            InventoryItem item = inventoryRepository.findById(reservation.getItemId()).orElse(null);
            if (item == null) continue;

            int releaseQty = Math.min(reservation.getQuantity(), remaining);
            movementService.release(item, releaseQty, ReferenceType.PO.name(), poId);

            if (releaseQty >= reservation.getQuantity()) {
                reservation.setStatus(ReservationStatus.FULFILLED.name());
            } else {
                reservation.setQuantity(reservation.getQuantity() - releaseQty);
            }
            reservationRepository.save(reservation);
            remaining -= releaseQty;
        }
    }

    @Transactional(readOnly = true)
    public List<StockReservation> listReservations(Long tenantId, String status) {
        if (status != null && !status.isBlank()) {
            return reservationRepository.findByTenantIdAndStatus(tenantId, status.trim().toUpperCase());
        }
        return reservationRepository.findByTenantId(tenantId);
    }

    @Transactional
    public StockReservation createManual(ReservationRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = resolveItem(tenantId, request.getItemId(), request.getItemCode());
        int qty = request.getQuantity();
        if (item.getAvailable() < qty) {
            throw new InventoryException(
                "Insufficient available stock for " + item.getItemCode()
                    + " (available " + item.getAvailable() + ", requested " + qty + ")");
        }

        Long locationId = request.getLocationId() != null ? request.getLocationId() : item.getLocationId();
        movementService.reserve(item, qty, ReferenceType.MANUAL.name(), request.getReferenceId());

        StockReservation reservation = new StockReservation();
        reservation.setTenantId(tenantId);
        reservation.setItemId(item.getId());
        reservation.setItemCode(item.getItemCode());
        reservation.setLocationId(locationId);
        reservation.setQuantity(qty);
        reservation.setReferenceType(ReferenceType.MANUAL.name());
        reservation.setReferenceId(request.getReferenceId());
        reservation.setStatus(ReservationStatus.ACTIVE.name());
        return reservationRepository.save(reservation);
    }

    @Transactional
    public StockReservation release(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        StockReservation reservation = reservationRepository.findById(id)
            .orElseThrow(() -> new InventoryException("Reservation not found: " + id));
        if (!tenantId.equals(reservation.getTenantId())) {
            throw new InventoryException("Reservation not found: " + id);
        }
        if (!ReservationStatus.ACTIVE.name().equals(reservation.getStatus())) {
            throw new InventoryException("Only ACTIVE reservations can be released (status=" + reservation.getStatus() + ")");
        }

        InventoryItem item = inventoryRepository.findById(reservation.getItemId())
            .orElseThrow(() -> new InventoryException("Inventory item not found for reservation"));
        movementService.release(item, reservation.getQuantity(),
            reservation.getReferenceType(), reservation.getReferenceId());

        reservation.setStatus(ReservationStatus.RELEASED.name());
        return reservationRepository.save(reservation);
    }

    private InventoryItem resolveItem(Long tenantId, Long itemId, String itemCode) {
        if (itemId != null) {
            InventoryItem item = inventoryRepository.findById(itemId)
                .orElseThrow(() -> new InventoryException("Item not found: " + itemId));
            if (!tenantId.equals(item.getTenantId())) {
                throw new InventoryException("Item not found: " + itemId);
            }
            return item;
        }
        if (itemCode != null && !itemCode.isBlank()) {
            return inventoryRepository.findByTenantIdAndItemCode(tenantId, itemCode.trim())
                .orElseThrow(() -> new InventoryException("Item not found: " + itemCode));
        }
        throw new InventoryException("itemId or itemCode is required");
    }
}
