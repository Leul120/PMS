package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.TrackingModes;
import com.procurement.inventoryservice.domain.TransferStatus;
import com.procurement.inventoryservice.dto.TransferLineRequest;
import com.procurement.inventoryservice.dto.TransferRequest;
import com.procurement.inventoryservice.dto.TransferResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.entity.LotBatch;
import com.procurement.inventoryservice.entity.StockTransfer;
import com.procurement.inventoryservice.entity.StockTransferLine;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.repository.LotBatchRepository;
import com.procurement.inventoryservice.repository.StockTransferLineRepository;
import com.procurement.inventoryservice.repository.StockTransferRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Inter-location transfers:
 * {@code DRAFT → ship → IN_TRANSIT → receive → COMPLETED}, or cancel while DRAFT.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransferService {

    private final StockTransferRepository transferRepository;
    private final StockTransferLineRepository transferLineRepository;
    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final LotBatchRepository lotBatchRepository;
    private final MovementService movementService;
    private final LotSerialService lotSerialService;

    @Transactional
    public TransferResponse create(TransferRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Location from = requireLocation(tenantId, request.getFromLocationId(), "From");
        Location to = requireLocation(tenantId, request.getToLocationId(), "To");
        if (from.getId().equals(to.getId())) {
            throw new InventoryException("Cannot transfer to the same location");
        }

        StockTransfer transfer = new StockTransfer();
        transfer.setTenantId(tenantId);
        transfer.setTransferNumber("TR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        transfer.setFromLocationId(from.getId());
        transfer.setToLocationId(to.getId());
        transfer.setStatus(TransferStatus.DRAFT.name());
        transfer.setNotes(request.getNotes());
        transfer.setCreatedBy(userId);
        transfer = transferRepository.save(transfer);

        List<StockTransferLine> lines = new ArrayList<>();
        for (TransferLineRequest lineReq : request.getLines()) {
            lines.add(saveLine(tenantId, transfer.getId(), lineReq));
        }
        return toResponse(transfer, lines);
    }

    @Transactional
    public TransferResponse ship(Long transferId) {
        StockTransfer transfer = findOwned(transferId);
        if (!TransferStatus.DRAFT.name().equals(transfer.getStatus())) {
            throw new InventoryException("Only DRAFT transfers can be shipped (status=" + transfer.getStatus() + ")");
        }
        List<StockTransferLine> lines = transferLineRepository.findByTransferId(transferId);
        if (lines.isEmpty()) {
            throw new InventoryException("Transfer has no lines");
        }

        for (StockTransferLine line : lines) {
            InventoryItem item = inventoryRepository.findById(line.getItemId())
                .orElseThrow(() -> new InventoryException("Item not found: " + line.getItemId()));
            int qty = line.getQuantity();

            String usedLot = line.getLotNumber();
            if (TrackingModes.isTracked(item.getTrackingMode())) {
                usedLot = lotSerialService.consumeOutbound(
                    item, qty, transfer.getFromLocationId(), line.getLotNumber(), null, true);
                line.setLotNumber(usedLot);
            }
            movementService.transferOutPositionOnly(
                item, qty, transfer.getFromLocationId(), transfer.getId(), usedLot);

            line.setShippedQuantity(qty);
            transferLineRepository.save(line);
        }

        transfer.setStatus(TransferStatus.IN_TRANSIT.name());
        transfer.setShippedAt(LocalDateTime.now());
        transferRepository.save(transfer);
        log.info("Shipped transfer {}", transfer.getTransferNumber());
        return toResponse(transfer, lines);
    }

    @Transactional
    public TransferResponse receive(Long transferId) {
        StockTransfer transfer = findOwned(transferId);
        if (!TransferStatus.IN_TRANSIT.name().equals(transfer.getStatus())) {
            throw new InventoryException("Only IN_TRANSIT transfers can be received (status=" + transfer.getStatus() + ")");
        }
        List<StockTransferLine> lines = transferLineRepository.findByTransferId(transferId);

        for (StockTransferLine line : lines) {
            InventoryItem item = inventoryRepository.findById(line.getItemId())
                .orElseThrow(() -> new InventoryException("Item not found: " + line.getItemId()));
            int qty = line.getShippedQuantity() != null ? line.getShippedQuantity() : line.getQuantity();

            movementService.transferIn(item, qty, transfer.getToLocationId(), transfer.getId(), line.getLotNumber());

            if (TrackingModes.isLot(item.getTrackingMode()) && line.getLotNumber() != null) {
                var expiry = lotBatchRepository
                    .findByTenantIdAndItemIdAndLotNumberAndLocationId(
                        item.getTenantId(), item.getId(), line.getLotNumber(), transfer.getFromLocationId())
                    .map(LotBatch::getExpiryDate)
                    .orElse(null);
                lotSerialService.recordReceipt(item, qty, transfer.getToLocationId(),
                    line.getLotNumber(), null, expiry, "TRANSFER", transfer.getId());
            }
            if (TrackingModes.isSerial(item.getTrackingMode())) {
                lotSerialService.completeSerialTransfer(item, qty, transfer.getToLocationId(), null);
            }

            line.setReceivedQuantity(qty);
            transferLineRepository.save(line);
        }

        transfer.setStatus(TransferStatus.COMPLETED.name());
        transfer.setCompletedAt(LocalDateTime.now());
        transferRepository.save(transfer);
        log.info("Received transfer {}", transfer.getTransferNumber());
        return toResponse(transfer, lines);
    }

    @Transactional
    public TransferResponse cancel(Long transferId) {
        StockTransfer transfer = findOwned(transferId);
        if (!TransferStatus.DRAFT.name().equals(transfer.getStatus())) {
            throw new InventoryException("Only DRAFT transfers can be cancelled");
        }
        transfer.setStatus(TransferStatus.CANCELLED.name());
        transferRepository.save(transfer);
        return toResponse(transfer, transferLineRepository.findByTransferId(transferId));
    }

    /** Legacy one-shot: draft → ship → receive. */
    @Transactional
    public TransferResponse createAndComplete(TransferRequest request, Long userId) {
        TransferResponse draft = create(request, userId);
        ship(draft.getId());
        return receive(draft.getId());
    }

    @Transactional(readOnly = true)
    public List<StockTransfer> listTransfers() {
        return transferRepository.findByTenantId(TenantContext.requireCurrentTenant());
    }

    @Transactional(readOnly = true)
    public TransferResponse get(Long id) {
        StockTransfer transfer = findOwned(id);
        return toResponse(transfer, transferLineRepository.findByTransferId(id));
    }

    private StockTransferLine saveLine(Long tenantId, Long transferId, TransferLineRequest lineReq) {
        InventoryItem item = inventoryRepository.findByTenantIdAndItemCode(tenantId, lineReq.getItemCode().trim())
            .orElseThrow(() -> new InventoryException("Item not found: " + lineReq.getItemCode()));
        if (lineReq.getQuantity() == null || lineReq.getQuantity() <= 0) {
            throw new InventoryException("Transfer quantity must be positive for " + lineReq.getItemCode());
        }
        StockTransferLine line = new StockTransferLine();
        line.setTenantId(tenantId);
        line.setTransferId(transferId);
        line.setItemId(item.getId());
        line.setItemCode(item.getItemCode());
        line.setQuantity(lineReq.getQuantity());
        line.setLotNumber(lineReq.getLotNumber());
        return transferLineRepository.save(line);
    }

    private Location requireLocation(Long tenantId, Long id, String label) {
        Location loc = locationRepository.findById(id)
            .orElseThrow(() -> new InventoryException(label + " location not found"));
        if (!tenantId.equals(loc.getTenantId())) {
            throw new InventoryException(label + " location not found");
        }
        return loc;
    }

    private StockTransfer findOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        StockTransfer transfer = transferRepository.findById(id)
            .orElseThrow(() -> new InventoryException("Transfer not found: " + id));
        if (!tenantId.equals(transfer.getTenantId())) {
            throw new InventoryException("Transfer not found: " + id);
        }
        return transfer;
    }

    private TransferResponse toResponse(StockTransfer transfer, List<StockTransferLine> lines) {
        return TransferResponse.builder()
            .id(transfer.getId())
            .tenantId(transfer.getTenantId())
            .transferNumber(transfer.getTransferNumber())
            .fromLocationId(transfer.getFromLocationId())
            .toLocationId(transfer.getToLocationId())
            .status(transfer.getStatus())
            .notes(transfer.getNotes())
            .createdBy(transfer.getCreatedBy())
            .createdAt(transfer.getCreatedAt())
            .shippedAt(transfer.getShippedAt())
            .completedAt(transfer.getCompletedAt())
            .lines(lines.stream().map(l -> TransferResponse.TransferLineResponse.builder()
                .id(l.getId())
                .itemId(l.getItemId())
                .itemCode(l.getItemCode())
                .quantity(l.getQuantity())
                .shippedQuantity(l.getShippedQuantity())
                .receivedQuantity(l.getReceivedQuantity())
                .lotNumber(l.getLotNumber())
                .build()).toList())
            .build();
    }
}
