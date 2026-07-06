package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.domain.ReturnStatus;
import com.procurement.inventoryservice.dto.ReturnRequest;
import com.procurement.inventoryservice.dto.ReturnResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.StockReturn;
import com.procurement.inventoryservice.entity.StockReturnLine;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.StockReturnLineRepository;
import com.procurement.inventoryservice.repository.StockReturnRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReturnService {

    private final StockReturnRepository returnRepository;
    private final StockReturnLineRepository lineRepository;
    private final InventoryRepository inventoryRepository;
    private final MovementService movementService;
    private final LocationService locationService;

    @Transactional(readOnly = true)
    public List<ReturnResponse> list() {
        Long tenantId = TenantContext.requireCurrentTenant();
        return returnRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public ReturnResponse get(Long id) {
        return toResponse(require(id));
    }

    @Transactional
    public ReturnResponse create(ReturnRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Long locationId = request.getLocationId() != null
            ? request.getLocationId()
            : locationService.ensureDefaultWarehouse(tenantId).getId();

        String refType = normalizeRef(request.getReferenceType());

        StockReturn stockReturn = new StockReturn();
        stockReturn.setTenantId(tenantId);
        stockReturn.setReturnNumber("RMA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        stockReturn.setStatus(ReturnStatus.DRAFT.name());
        stockReturn.setLocationId(locationId);
        stockReturn.setReferenceType(refType);
        stockReturn.setReferenceId(request.getReferenceId());
        stockReturn.setReasonCode(request.getReasonCode());
        stockReturn.setNotes(request.getNotes());
        stockReturn.setCreatedBy(userId);
        stockReturn = returnRepository.save(stockReturn);

        List<StockReturnLine> lines = new ArrayList<>();
        for (ReturnRequest.ReturnLineRequest lineReq : request.getLines()) {
            InventoryItem item = inventoryRepository
                .findByTenantIdAndItemCode(tenantId, lineReq.getItemCode().trim())
                .orElseThrow(() -> new InventoryException("Item not found: " + lineReq.getItemCode()));
            StockReturnLine line = new StockReturnLine();
            line.setTenantId(tenantId);
            line.setReturnId(stockReturn.getId());
            line.setItemId(item.getId());
            line.setItemCode(item.getItemCode());
            line.setQuantity(lineReq.getQuantity());
            line.setLotNumber(blankToNull(lineReq.getLotNumber()));
            line.setSerialNumber(blankToNull(lineReq.getSerialNumber()));
            lines.add(lineRepository.save(line));
        }

        return toResponse(stockReturn, lines);
    }

    @Transactional
    public ReturnResponse receive(Long id, Long userId) {
        StockReturn stockReturn = require(id);
        if (!ReturnStatus.DRAFT.name().equals(stockReturn.getStatus())) {
            throw new InventoryException("Only DRAFT returns can be received (status=" + stockReturn.getStatus() + ")");
        }

        List<StockReturnLine> lines = lineRepository.findByReturnId(id);
        if (lines.isEmpty()) throw new InventoryException("Return has no lines");

        for (StockReturnLine line : lines) {
            InventoryItem item = inventoryRepository.findById(line.getItemId())
                .orElseThrow(() -> new InventoryException("Item not found for return line"));
            movementService.processReturn(
                item, line.getQuantity(), stockReturn.getReasonCode(), stockReturn.getNotes(),
                stockReturn.getLocationId(), userId, stockReturn.getId(),
                line.getLotNumber(), line.getSerialNumber());
        }

        stockReturn.setStatus(ReturnStatus.RECEIVED.name());
        stockReturn.setReceivedAt(LocalDateTime.now());
        return toResponse(returnRepository.save(stockReturn), lines);
    }

    @Transactional
    public ReturnResponse cancel(Long id) {
        StockReturn stockReturn = require(id);
        if (!ReturnStatus.DRAFT.name().equals(stockReturn.getStatus())) {
            throw new InventoryException("Only DRAFT returns can be cancelled");
        }
        stockReturn.setStatus(ReturnStatus.CANCELLED.name());
        return toResponse(returnRepository.save(stockReturn));
    }

    private StockReturn require(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return returnRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("Return not found: " + id));
    }

    private String normalizeRef(String ref) {
        if (ref == null || ref.isBlank()) return ReferenceType.MANUAL.name();
        String upper = ref.trim().toUpperCase(Locale.ROOT);
        if (upper.equals(ReferenceType.PO.name())
            || upper.equals(ReferenceType.DELIVERY.name())
            || upper.equals(ReferenceType.MANUAL.name())) {
            return upper;
        }
        throw new InventoryException("referenceType must be PO, DELIVERY, or MANUAL");
    }

    private ReturnResponse toResponse(StockReturn stockReturn) {
        return toResponse(stockReturn, lineRepository.findByReturnId(stockReturn.getId()));
    }

    private ReturnResponse toResponse(StockReturn stockReturn, List<StockReturnLine> lines) {
        return ReturnResponse.builder()
            .id(stockReturn.getId())
            .returnNumber(stockReturn.getReturnNumber())
            .status(stockReturn.getStatus())
            .locationId(stockReturn.getLocationId())
            .referenceType(stockReturn.getReferenceType())
            .referenceId(stockReturn.getReferenceId())
            .reasonCode(stockReturn.getReasonCode())
            .notes(stockReturn.getNotes())
            .createdAt(stockReturn.getCreatedAt())
            .receivedAt(stockReturn.getReceivedAt())
            .lines(lines.stream().map(l -> ReturnResponse.Line.builder()
                .id(l.getId())
                .itemCode(l.getItemCode())
                .quantity(l.getQuantity())
                .lotNumber(l.getLotNumber())
                .serialNumber(l.getSerialNumber())
                .build()).toList())
            .build();
    }

    private static String blankToNull(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }
}
