package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.PurchaseSupplyResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.PurchaseSupply;
import com.procurement.inventoryservice.entity.PurchaseSupplyLine;
import com.procurement.inventoryservice.event.DeliveryCompletedLineListenerDTO;
import com.procurement.inventoryservice.event.PoApprovedLineListenerDTO;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.PurchaseSupplyLineRepository;
import com.procurement.inventoryservice.repository.PurchaseSupplyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PurchaseSupplyService {

    private static final List<String> OPEN_STATUSES = List.of("OPEN", "PARTIAL");

    private final PurchaseSupplyRepository supplyRepository;
    private final PurchaseSupplyLineRepository lineRepository;
    private final InventoryRepository inventoryRepository;

    /**
     * Create or refresh expected inbound supply from an approved PO.
     * Does not touch on-hand or reserved quantities.
     */
    @Transactional
    public PurchaseSupply upsertFromPoApproved(Long tenantId, Long poId, Long vendorId,
                                               List<PoApprovedLineListenerDTO> lines) {
        if (poId == null) throw new InventoryException("poId is required for purchase supply");
        Optional<PurchaseSupply> existing = supplyRepository.findByTenantIdAndPoId(tenantId, poId);
        if (existing.isPresent()) {
            log.info("Purchase supply already exists for PO {} — skipping recreate", poId);
            return existing.get();
        }

        PurchaseSupply supply = new PurchaseSupply();
        supply.setTenantId(tenantId);
        supply.setPoId(poId);
        supply.setVendorId(vendorId);
        supply.setStatus("OPEN");

        if (lines != null) {
            for (PoApprovedLineListenerDTO line : lines) {
                if (line.getItemCode() == null || line.getItemCode().isBlank()) continue;
                int qty = line.getQuantity() != null ? line.getQuantity() : 0;
                if (qty <= 0) continue;

                PurchaseSupplyLine sl = new PurchaseSupplyLine();
                sl.setTenantId(tenantId);
                sl.setPoId(poId);
                sl.setSupply(supply);
                sl.setItemCode(line.getItemCode().trim());
                sl.setItemName(line.getItemName());
                sl.setQtyOrdered(qty);
                sl.setQtyReceived(0);
                sl.setQtyCancelled(0);
                sl.setUnit(line.getUnit());
                sl.setUnitCost(toBigDecimal(line.getUnitPrice()));
                sl.setStatus("OPEN");

                inventoryRepository.findByTenantIdAndItemCode(tenantId, sl.getItemCode())
                    .ifPresent(item -> {
                        sl.setItemId(item.getId());
                        sl.setDestinationLocationId(item.getLocationId());
                    });

                supply.getLines().add(sl);
            }
        }

        if (supply.getLines().isEmpty()) {
            log.warn("PO {} approved with no usable lines — creating empty OPEN supply header", poId);
        }
        return supplyRepository.save(supply);
    }

    /**
     * Apply delivered qty against a specific supply line. Returns unit cost / poId for movement linking.
     */
    @Transactional
    public SupplyReceiveResult receiveAgainstLine(Long tenantId, Long supplyLineId, int qtyDelivered,
                                                  Long destinationLocationId) {
        if (supplyLineId == null || qtyDelivered <= 0) {
            throw new InventoryException("supplyLineId and positive quantity are required");
        }
        PurchaseSupplyLine line = lineRepository.findById(supplyLineId)
            .orElseThrow(() -> new InventoryException("Supply line not found: " + supplyLineId));
        if (!tenantId.equals(line.getTenantId())) {
            throw new InventoryException("Supply line not found: " + supplyLineId);
        }
        if (!OPEN_STATUSES.contains(line.getStatus())) {
            throw new InventoryException("Supply line is not open (status=" + line.getStatus() + ")");
        }

        line.setQtyReceived(line.getQtyReceived() + qtyDelivered);
        if (destinationLocationId != null) {
            line.setDestinationLocationId(destinationLocationId);
        }
        refreshLineStatus(line);
        PurchaseSupply supply = line.getSupply();
        if (supply != null) {
            refreshHeaderStatus(supply);
            supplyRepository.save(supply);
        } else {
            lineRepository.save(line);
        }
        Long poId = line.getPoId() != null ? line.getPoId()
            : (supply != null ? supply.getPoId() : null);
        return new SupplyReceiveResult(line.getItemCode(), poId, line.getUnitCost(), line.remaining());
    }

    public record SupplyReceiveResult(String itemCode, Long poId, BigDecimal unitCost, int remainingAfter) {}

    /**
     * Apply delivered qty against open supply for the PO. Returns unit cost from the line if present.
     */
    @Transactional
    public BigDecimal applyDeliveryReceipt(Long tenantId, Long poId, String itemCode, int qtyDelivered,
                                           Long destinationLocationId) {
        if (poId == null || itemCode == null || qtyDelivered <= 0) return null;

        PurchaseSupply supply = supplyRepository.findByTenantIdAndPoId(tenantId, poId).orElse(null);
        if (supply == null) {
            log.warn("No purchase supply for PO {} — receiving without supply reconciliation", poId);
            return null;
        }

        PurchaseSupplyLine match = supply.getLines().stream()
            .filter(l -> itemCode.equalsIgnoreCase(l.getItemCode()))
            .filter(l -> OPEN_STATUSES.contains(l.getStatus()))
            .findFirst()
            .orElse(null);

        if (match == null) {
            log.warn("No open supply line for PO {} item {} — receiving without line update", poId, itemCode);
            return null;
        }

        match.setQtyReceived(match.getQtyReceived() + qtyDelivered);
        if (destinationLocationId != null) {
            match.setDestinationLocationId(destinationLocationId);
        }
        refreshLineStatus(match);
        refreshHeaderStatus(supply);
        supplyRepository.save(supply);
        return match.getUnitCost();
    }

    @Transactional(readOnly = true)
    public int onOrderQty(Long tenantId, String itemCode) {
        Integer sum = lineRepository.sumRemainingByItemCode(tenantId, itemCode);
        return sum != null ? Math.max(0, sum) : 0;
    }

    @Transactional(readOnly = true)
    public List<PurchaseSupplyResponse> list(Long tenantId, boolean openOnly) {
        List<PurchaseSupply> supplies = openOnly
            ? supplyRepository.findByTenantIdAndStatusIn(tenantId, OPEN_STATUSES)
            : supplyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        List<PurchaseSupplyResponse> result = new ArrayList<>();
        for (PurchaseSupply s : supplies) {
            result.add(toResponse(s));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<PurchaseSupplyResponse.Line> listOpenLines(Long tenantId) {
        List<PurchaseSupplyLine> lines = lineRepository.findByTenantIdAndStatusIn(tenantId, OPEN_STATUSES);
        List<PurchaseSupplyResponse.Line> result = new ArrayList<>();
        for (PurchaseSupplyLine l : lines) {
            Long poId = l.getPoId() != null ? l.getPoId()
                : (l.getSupply() != null ? l.getSupply().getPoId() : null);
            Long vendorId = l.getSupply() != null ? l.getSupply().getVendorId() : null;
            result.add(toLineResponse(l, poId, vendorId));
        }
        return result;
    }

    private void refreshLineStatus(PurchaseSupplyLine line) {
        if (line.getQtyCancelled() >= line.getQtyOrdered()) {
            line.setStatus("CANCELLED");
        } else if (line.getQtyReceived() >= line.getQtyOrdered() - line.getQtyCancelled()) {
            line.setStatus("CLOSED");
        } else if (line.getQtyReceived() > 0) {
            line.setStatus("PARTIAL");
        } else {
            line.setStatus("OPEN");
        }
    }

    private void refreshHeaderStatus(PurchaseSupply supply) {
        if (supply.getLines().isEmpty()) {
            supply.setStatus("OPEN");
            return;
        }
        boolean anyActive = false;
        boolean anyReceived = false;
        boolean allCancelled = true;
        for (PurchaseSupplyLine l : supply.getLines()) {
            if (!"CANCELLED".equals(l.getStatus()) && !"CLOSED".equals(l.getStatus())) {
                anyActive = true;
            }
            if (l.getQtyReceived() != null && l.getQtyReceived() > 0) anyReceived = true;
            if (!"CANCELLED".equals(l.getStatus())) allCancelled = false;
        }
        if (allCancelled) {
            supply.setStatus("CANCELLED");
        } else if (!anyActive) {
            supply.setStatus("CLOSED");
        } else if (anyReceived) {
            supply.setStatus("PARTIAL");
        } else {
            supply.setStatus("OPEN");
        }
    }

    private PurchaseSupplyResponse toResponse(PurchaseSupply s) {
        List<PurchaseSupplyResponse.Line> lines = new ArrayList<>();
        for (PurchaseSupplyLine l : s.getLines()) {
            lines.add(toLineResponse(l, s.getPoId(), s.getVendorId()));
        }
        return PurchaseSupplyResponse.builder()
            .id(s.getId())
            .poId(s.getPoId())
            .vendorId(s.getVendorId())
            .status(s.getStatus())
            .expectedDate(s.getExpectedDate())
            .createdAt(s.getCreatedAt())
            .lines(lines)
            .build();
    }

    private PurchaseSupplyResponse.Line toLineResponse(PurchaseSupplyLine l, Long poId, Long vendorId) {
        return PurchaseSupplyResponse.Line.builder()
            .id(l.getId())
            .poId(poId)
            .vendorId(vendorId)
            .itemId(l.getItemId())
            .itemCode(l.getItemCode())
            .itemName(l.getItemName())
            .qtyOrdered(l.getQtyOrdered())
            .qtyReceived(l.getQtyReceived())
            .qtyCancelled(l.getQtyCancelled())
            .qtyRemaining(l.remaining())
            .unitCost(l.getUnitCost())
            .unit(l.getUnit())
            .destinationLocationId(l.getDestinationLocationId())
            .eta(l.getEta())
            .status(l.getStatus())
            .build();
    }

    private BigDecimal toBigDecimal(Object unitPrice) {
        if (unitPrice == null) return null;
        if (unitPrice instanceof BigDecimal bd) return bd;
        if (unitPrice instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(unitPrice.toString());
        } catch (Exception e) {
            return null;
        }
    }
}
