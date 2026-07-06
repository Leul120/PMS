package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.RfScanRequest;
import com.procurement.inventoryservice.dto.RfScanResponse;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.entity.PackOrderLine;
import com.procurement.inventoryservice.entity.WarehouseTask;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.repository.PackOrderLineRepository;
import com.procurement.inventoryservice.repository.WarehouseTaskRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guided RF / scanner workflows — step hints for location → item → qty confirm.
 */
@Service
@RequiredArgsConstructor
public class RfWorkflowService {

    private final WarehouseService warehouseService;
    private final WarehouseTaskService taskService;
    private final WarehouseDepthService depthService;
    private final LocationRepository locationRepository;
    private final WarehouseTaskRepository taskRepository;
    private final PackOrderLineRepository packLineRepository;

    @Transactional
    public RfScanResponse scan(RfScanRequest request, Long userId) {
        if (request.getPackId() != null) {
            return confirmPackScan(request);
        }
        if (request.getTaskId() != null) {
            return advanceTask(request, userId);
        }
        // Free-form lookup: location then item
        if (request.getLocationCode() != null && !request.getLocationCode().isBlank()) {
            Long tenantId = TenantContext.requireCurrentTenant();
            Location loc = locationRepository.findByTenantIdAndCode(tenantId, request.getLocationCode().trim())
                .orElseThrow(() -> new InventoryException("Location not found: " + request.getLocationCode()));
            Map<String, Object> lookup = new LinkedHashMap<>();
            lookup.put("locationId", loc.getId());
            lookup.put("code", loc.getCode());
            lookup.put("aisle", loc.getAisle());
            lookup.put("bay", loc.getBay());
            lookup.put("pickSequence", loc.getPickSequence());
            return RfScanResponse.builder()
                .step("LOCATION_CONFIRMED")
                .message("Location " + loc.getCode() + " — scan item next")
                .complete(false)
                .lookup(lookup)
                .nextHints(List.of(Map.of("action", "scan_item", "hint", "Scan SKU or barcode")))
                .build();
        }
        String code = request.getBarcode() != null && !request.getBarcode().isBlank()
            ? request.getBarcode() : request.getItemCode();
        if (code == null || code.isBlank()) {
            throw new InventoryException("Provide locationCode, barcode/itemCode, taskId, or packId");
        }
        var barcode = warehouseService.lookup(code);
        Map<String, Object> lookup = new LinkedHashMap<>();
        lookup.put("itemId", barcode.getItemId());
        lookup.put("itemCode", barcode.getItemCode());
        lookup.put("name", barcode.getName());
        lookup.put("onHand", barcode.getQuantityOnHand());
        lookup.put("available", barcode.getAvailable());
        return RfScanResponse.builder()
            .step("ITEM_FOUND")
            .message("Item " + barcode.getItemCode() + " — confirm qty or start putaway/pick")
            .complete(false)
            .lookup(lookup)
            .nextHints(List.of(
                Map.of("action", "confirm_qty", "hint", "Enter quantity"),
                Map.of("action", "putaway_suggest", "hint", "Get putaway suggestion")
            ))
            .build();
    }

    private RfScanResponse confirmPackScan(RfScanRequest request) {
        Long packId = request.getPackId();
        var confirm = new com.procurement.inventoryservice.dto.PackLineConfirmRequest();
        confirm.setItemCode(request.getItemCode());
        confirm.setBarcode(request.getBarcode());
        confirm.setQuantity(request.getQuantity());
        var pack = depthService.confirmPackLine(packId, confirm);
        List<PackOrderLine> lines = packLineRepository.findByPackId(packId);
        long remaining = lines.stream().filter(l -> !l.isPacked()).count();
        List<Map<String, Object>> hints = new ArrayList<>();
        lines.stream().filter(l -> !l.isPacked()).limit(3).forEach(l ->
            hints.add(Map.of(
                "itemCode", l.getItemCode(),
                "qtyRemaining", (l.getQuantity() != null ? l.getQuantity() : 0)
                    - (l.getPackedQuantity() != null ? l.getPackedQuantity() : 0)
            )));
        return RfScanResponse.builder()
            .step(remaining == 0 ? "PACK_COMPLETE" : "PACK_LINE_PARTIAL")
            .message(remaining == 0 ? "All lines packed" : remaining + " line(s) remaining")
            .complete(remaining == 0)
            .packId(packId)
            .nextHints(hints)
            .build();
    }

    private RfScanResponse advanceTask(RfScanRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        WarehouseTask task = taskRepository.findByIdAndTenantId(request.getTaskId(), tenantId)
            .orElseThrow(() -> new InventoryException("Task not found: " + request.getTaskId()));
        if ("OPEN".equals(task.getStatus()) || "ASSIGNED".equals(task.getStatus())) {
            taskService.start(task.getId(), userId);
        }
        String code = request.getBarcode() != null ? request.getBarcode() : request.getItemCode();
        if (task.getItemCode() != null && code != null && !code.isBlank()
            && !task.getItemCode().equalsIgnoreCase(code.trim())) {
            // try barcode resolve
            try {
                var looked = warehouseService.lookup(code.trim());
                if (!task.getItemCode().equalsIgnoreCase(looked.getItemCode())) {
                    throw new InventoryException("Scanned " + looked.getItemCode()
                        + " but task expects " + task.getItemCode());
                }
            } catch (InventoryException e) {
                if (!task.getItemCode().equalsIgnoreCase(code.trim())) throw e;
            }
        }
        if (request.getQuantity() != null && task.getQuantity() != null
            && !request.getQuantity().equals(task.getQuantity())) {
            throw new InventoryException("Expected qty " + task.getQuantity()
                + ", scanned " + request.getQuantity());
        }
        if (request.getQuantity() != null || (code != null && !code.isBlank())) {
            taskService.complete(task.getId());
            return RfScanResponse.builder()
                .step("TASK_COMPLETE")
                .message("Task " + task.getTaskNumber() + " completed")
                .complete(true)
                .taskId(task.getId())
                .build();
        }
        return RfScanResponse.builder()
            .step("TASK_STARTED")
            .message("Scan item " + task.getItemCode() + " qty " + task.getQuantity())
            .complete(false)
            .taskId(task.getId())
            .nextHints(List.of(Map.of(
                "action", "scan_item",
                "itemCode", task.getItemCode() != null ? task.getItemCode() : "",
                "quantity", task.getQuantity() != null ? task.getQuantity() : 0
            )))
            .build();
    }
}
