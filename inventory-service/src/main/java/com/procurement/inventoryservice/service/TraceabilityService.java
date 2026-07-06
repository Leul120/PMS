package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.TraceabilityReport;
import com.procurement.inventoryservice.entity.LotBatch;
import com.procurement.inventoryservice.entity.SerialNumber;
import com.procurement.inventoryservice.entity.StockMovement;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.LotBatchRepository;
import com.procurement.inventoryservice.repository.SerialNumberRepository;
import com.procurement.inventoryservice.repository.StockMovementRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TraceabilityService {

    private final LotBatchRepository lotBatchRepository;
    private final SerialNumberRepository serialNumberRepository;
    private final StockMovementRepository movementRepository;

    @Transactional(readOnly = true)
    public TraceabilityReport byLot(String lotNumber) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (lotNumber == null || lotNumber.isBlank()) {
            throw new InventoryException("lotNumber is required");
        }
        String lot = lotNumber.trim();
        List<LotBatch> lots = lotBatchRepository.findByTenantIdAndLotNumber(tenantId, lot);
        List<StockMovement> movements = movementRepository.findByTenantIdAndLotNumber(tenantId, lot);

        TraceabilityReport report = TraceabilityReport.builder()
            .queryType("LOT")
            .queryValue(lot)
            .build();
        for (LotBatch l : lots) {
            report.getLots().add(TraceabilityReport.LotLine.builder()
                .id(l.getId())
                .itemCode(l.getItemCode())
                .lotNumber(l.getLotNumber())
                .locationId(l.getLocationId())
                .quantity(l.getQuantity())
                .status(l.getStatus())
                .expiryDate(l.getExpiryDate())
                .receivedDate(l.getReceivedDate())
                .build());
        }
        addMovements(report, movements);
        return report;
    }

    @Transactional(readOnly = true)
    public TraceabilityReport bySerial(String serial) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (serial == null || serial.isBlank()) {
            throw new InventoryException("serial is required");
        }
        String s = serial.trim();
        SerialNumber sn = serialNumberRepository.findByTenantIdAndSerial(tenantId, s)
            .orElseThrow(() -> new InventoryException("Serial not found: " + s));

        List<StockMovement> movements = new ArrayList<>(
            movementRepository.findByTenantIdAndSerialNumberContaining(tenantId, s));
        // Also include movements for the item that may only have lot
        movements.sort(Comparator.comparing(StockMovement::getCreatedAt,
            Comparator.nullsLast(Comparator.naturalOrder())));

        TraceabilityReport report = TraceabilityReport.builder()
            .queryType("SERIAL")
            .queryValue(s)
            .build();
        report.getSerials().add(TraceabilityReport.SerialLine.builder()
            .id(sn.getId())
            .itemCode(sn.getItemCode())
            .serial(sn.getSerial())
            .locationId(sn.getLocationId())
            .status(sn.getStatus())
            .referenceType(sn.getReferenceType())
            .referenceId(sn.getReferenceId())
            .build());
        addMovements(report, movements);
        return report;
    }

    private void addMovements(TraceabilityReport report, List<StockMovement> movements) {
        for (StockMovement m : movements) {
            report.getMovements().add(TraceabilityReport.MovementLine.builder()
                .id(m.getId())
                .itemCode(m.getItemCode())
                .movementType(m.getMovementType())
                .quantityDelta(m.getQuantityDelta())
                .locationId(m.getLocationId())
                .lotNumber(m.getLotNumber())
                .serialNumber(m.getSerialNumber())
                .referenceType(m.getReferenceType())
                .referenceId(m.getReferenceId())
                .createdAt(m.getCreatedAt())
                .build());
        }
    }
}
