package com.procurement.inventoryservice.controller;

import com.procurement.inventoryservice.dto.*;
import com.procurement.inventoryservice.entity.*;
import com.procurement.inventoryservice.service.*;
import com.procurement.inventoryservice.tenant.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryExtendedController {

    private final LocationService locationService;
    private final MovementService movementService;
    private final TransferService transferService;
    private final CycleCountService cycleCountService;
    private final InventoryConfigService configService;
    private final AttributeDefinitionService attributeDefinitionService;
    private final ReasonCodeService reasonCodeService;
    private final ReservationService reservationService;
    private final LotSerialService lotSerialService;
    private final UomConversionService uomConversionService;
    private final KitBomService kitBomService;
    private final ValuationService valuationService;
    private final WarehouseService warehouseService;
    private final ModuleGuard moduleGuard;
    private final ReturnService returnService;
    private final InventoryReportService inventoryReportService;
    private final AttributeValueService attributeValueService;
    private final WarehouseDepthService warehouseDepthService;
    private final PurchaseSupplyService purchaseSupplyService;
    private final ReplenishmentService replenishmentService;
    private final TraceabilityService traceabilityService;
    private final WarehouseTaskService warehouseTaskService;
    private final HandlingUnitService handlingUnitService;
    private final RfWorkflowService rfWorkflowService;
    private final OutboxService outboxService;

    @GetMapping("/locations")
    public ResponseEntity<List<LocationResponse>> listLocations(
            @RequestParam(required = false) Boolean activeOnly) {
        return ResponseEntity.ok(locationService.listLocations(activeOnly));
    }

    @PostMapping("/locations")
    public ResponseEntity<LocationResponse> createLocation(@Valid @RequestBody LocationRequest request) {
        return ResponseEntity.ok(locationService.create(request));
    }

    @PutMapping("/locations/{id}")
    public ResponseEntity<LocationResponse> updateLocation(
            @PathVariable Long id, @Valid @RequestBody LocationRequest request) {
        return ResponseEntity.ok(locationService.update(id, request));
    }

    @DeleteMapping("/locations/{id}")
    public ResponseEntity<Void> deactivateLocation(@PathVariable Long id) {
        locationService.deactivate(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/movements")
    public ResponseEntity<Page<StockMovement>> listMovements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String itemCode) {
        return ResponseEntity.ok(movementService.listMovements(page, size, itemCode));
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransferResponse> transfer(
            @Valid @RequestBody TransferRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        boolean complete = request.getCompleteImmediately() == null || request.getCompleteImmediately();
        if (complete) {
            return ResponseEntity.ok(transferService.createAndComplete(request, userId));
        }
        return ResponseEntity.ok(transferService.create(request, userId));
    }

    @GetMapping("/transfers")
    public ResponseEntity<List<StockTransfer>> listTransfers() {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        return ResponseEntity.ok(transferService.listTransfers());
    }

    @GetMapping("/transfers/{id}")
    public ResponseEntity<TransferResponse> getTransfer(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        return ResponseEntity.ok(transferService.get(id));
    }

    @PostMapping("/transfers/{id}/ship")
    public ResponseEntity<TransferResponse> shipTransfer(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        return ResponseEntity.ok(transferService.ship(id));
    }

    @PostMapping("/transfers/{id}/receive")
    public ResponseEntity<TransferResponse> receiveTransfer(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        return ResponseEntity.ok(transferService.receive(id));
    }

    @PostMapping("/transfers/{id}/cancel")
    public ResponseEntity<TransferResponse> cancelTransfer(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.TRANSFERS);
        return ResponseEntity.ok(transferService.cancel(id));
    }

    @PostMapping("/cycle-counts")
    public ResponseEntity<CycleCount> createCycleCount(
            @Valid @RequestBody CycleCountRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.CYCLE_COUNTS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(cycleCountService.create(request, userId));
    }

    @GetMapping("/cycle-counts")
    public ResponseEntity<List<CycleCount>> listCycleCounts() {
        moduleGuard.require(ModuleGuard.CYCLE_COUNTS);
        return ResponseEntity.ok(cycleCountService.list());
    }

    @GetMapping("/cycle-counts/{id}/lines")
    public ResponseEntity<List<CycleCountLine>> cycleCountLines(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.CYCLE_COUNTS);
        return ResponseEntity.ok(cycleCountService.getLines(id));
    }

    @PostMapping("/cycle-counts/{id}/submit")
    public ResponseEntity<CycleCount> submitCycleCount(
            @PathVariable Long id, @Valid @RequestBody CycleCountSubmitRequest request) {
        moduleGuard.require(ModuleGuard.CYCLE_COUNTS);
        return ResponseEntity.ok(cycleCountService.submit(id, request));
    }

    @PostMapping("/cycle-counts/{id}/post")
    public ResponseEntity<CycleCount> postCycleCount(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.CYCLE_COUNTS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(cycleCountService.post(id, userId));
    }

    @GetMapping("/config")
    public ResponseEntity<InventoryConfigResponse> getConfig() {
        return ResponseEntity.ok(configService.getConfig());
    }

    @PutMapping("/config")
    public ResponseEntity<InventoryConfigResponse> updateConfig(@RequestBody InventoryConfigRequest request) {
        return ResponseEntity.ok(configService.updateConfig(request));
    }

    @GetMapping("/attributes")
    public ResponseEntity<List<AttributeDefinition>> listAttributes(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String role) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        if (role != null && !role.isBlank()) {
            return ResponseEntity.ok(attributeValueService.listVisible(entityType, role));
        }
        return ResponseEntity.ok(attributeDefinitionService.list(entityType));
    }

    @PostMapping("/attributes")
    public ResponseEntity<AttributeDefinition> createAttribute(
            @Valid @RequestBody AttributeDefinitionRequest request) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        return ResponseEntity.ok(attributeDefinitionService.create(request));
    }

    @DeleteMapping("/attributes/{id}")
    public ResponseEntity<Void> deleteAttribute(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        attributeDefinitionService.delete(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/reason-codes")
    public ResponseEntity<List<ReasonCode>> listReasonCodes() {
        return ResponseEntity.ok(reasonCodeService.list());
    }

    @PostMapping("/reason-codes")
    public ResponseEntity<ReasonCode> createReasonCode(@Valid @RequestBody ReasonCodeRequest request) {
        return ResponseEntity.ok(reasonCodeService.create(request));
    }

    @DeleteMapping("/reason-codes/{id}")
    public ResponseEntity<Void> deleteReasonCode(@PathVariable Long id) {
        reasonCodeService.delete(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/reservations")
    public ResponseEntity<List<StockReservation>> listReservations(
            @RequestParam(required = false) String status) {
        moduleGuard.require(ModuleGuard.RESERVATIONS);
        return ResponseEntity.ok(reservationService.listReservations(
            TenantContext.requireCurrentTenant(), status));
    }

    @GetMapping("/on-order")
    public ResponseEntity<List<PurchaseSupplyResponse>> listOnOrder(
            @RequestParam(required = false, defaultValue = "true") boolean openOnly) {
        return ResponseEntity.ok(purchaseSupplyService.list(
            TenantContext.requireCurrentTenant(), openOnly));
    }

    @GetMapping("/on-order/lines")
    public ResponseEntity<List<PurchaseSupplyResponse.Line>> listOnOrderLines() {
        return ResponseEntity.ok(purchaseSupplyService.listOpenLines(
            TenantContext.requireCurrentTenant()));
    }

    @PostMapping("/reservations")
    public ResponseEntity<StockReservation> createReservation(
            @Valid @RequestBody ReservationRequest request) {
        moduleGuard.require(ModuleGuard.RESERVATIONS);
        return ResponseEntity.ok(reservationService.createManual(request));
    }

    @PostMapping("/reservations/{id}/release")
    public ResponseEntity<StockReservation> releaseReservation(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.RESERVATIONS);
        return ResponseEntity.ok(reservationService.release(id));
    }

    @GetMapping("/lots")
    public ResponseEntity<List<LotBatch>> listLots(@RequestParam(required = false) Long itemId) {
        moduleGuard.require(ModuleGuard.LOT_TRACKING);
        return ResponseEntity.ok(lotSerialService.listLots(TenantContext.requireCurrentTenant(), itemId));
    }

    @GetMapping("/lots/expiring")
    public ResponseEntity<List<LotBatch>> expiringLots(
            @RequestParam(defaultValue = "30") int withinDays) {
        moduleGuard.require(ModuleGuard.LOT_TRACKING);
        return ResponseEntity.ok(lotSerialService.listExpiring(TenantContext.requireCurrentTenant(), withinDays));
    }

    @PostMapping("/lots/{id}/status")
    public ResponseEntity<LotBatch> updateLotStatus(
            @PathVariable Long id, @Valid @RequestBody LotStatusRequest request) {
        moduleGuard.require(ModuleGuard.LOT_TRACKING);
        return ResponseEntity.ok(lotSerialService.updateLotStatus(
            TenantContext.requireCurrentTenant(), id, request.getStatus()));
    }

    @PostMapping("/lots/recall")
    public ResponseEntity<List<LotBatch>> recallLot(@RequestParam String lotNumber) {
        moduleGuard.require(ModuleGuard.LOT_TRACKING);
        return ResponseEntity.ok(lotSerialService.recallLot(
            TenantContext.requireCurrentTenant(), lotNumber));
    }

    @PostMapping("/lots/apply-expiry-holds")
    public ResponseEntity<Map<String, Integer>> applyExpiryHolds() {
        moduleGuard.require(ModuleGuard.LOT_TRACKING);
        int n = lotSerialService.applyExpiryHolds(TenantContext.requireCurrentTenant());
        return ResponseEntity.ok(Map.of("expiredLots", n));
    }

    @GetMapping("/trace")
    public ResponseEntity<TraceabilityReport> trace(
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String serial) {
        if (lotNumber != null && !lotNumber.isBlank()) {
            moduleGuard.require(ModuleGuard.LOT_TRACKING);
            return ResponseEntity.ok(traceabilityService.byLot(lotNumber));
        }
        if (serial != null && !serial.isBlank()) {
            moduleGuard.require(ModuleGuard.SERIAL_TRACKING);
            return ResponseEntity.ok(traceabilityService.bySerial(serial));
        }
        return ResponseEntity.badRequest().build();
    }

    @GetMapping("/serials")
    public ResponseEntity<List<SerialNumber>> listSerials(
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long locationId) {
        moduleGuard.require(ModuleGuard.SERIAL_TRACKING);
        return ResponseEntity.ok(lotSerialService.listSerials(
            TenantContext.requireCurrentTenant(), itemId, status, locationId));
    }

    @PostMapping("/serials/{id}/status")
    public ResponseEntity<SerialNumber> updateSerialStatus(
            @PathVariable Long id, @Valid @RequestBody LotStatusRequest request) {
        moduleGuard.require(ModuleGuard.SERIAL_TRACKING);
        return ResponseEntity.ok(lotSerialService.updateSerialStatus(
            TenantContext.requireCurrentTenant(), id, request.getStatus()));
    }

    @PostMapping("/serials/recall")
    public ResponseEntity<SerialNumber> recallSerial(@RequestParam String serial) {
        moduleGuard.require(ModuleGuard.SERIAL_TRACKING);
        return ResponseEntity.ok(lotSerialService.recallSerial(
            TenantContext.requireCurrentTenant(), serial));
    }

    @GetMapping("/uom-conversions")
    public ResponseEntity<List<UomConversion>> listUomConversions(
            @RequestParam(required = false) Long itemId) {
        return ResponseEntity.ok(uomConversionService.list(itemId));
    }

    @PostMapping("/uom-conversions")
    public ResponseEntity<UomConversion> createUomConversion(@Valid @RequestBody UomConversionRequest request) {
        return ResponseEntity.ok(uomConversionService.create(request));
    }

    @DeleteMapping("/uom-conversions/{id}")
    public ResponseEntity<Void> deleteUomConversion(@PathVariable Long id) {
        uomConversionService.delete(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/kits/{kitItemId}/bom")
    public ResponseEntity<List<KitComponent>> getKitBom(@PathVariable Long kitItemId) {
        moduleGuard.require(ModuleGuard.KITS);
        return ResponseEntity.ok(kitBomService.getBom(kitItemId));
    }

    @PutMapping("/kits/{kitItemId}/bom")
    public ResponseEntity<List<KitComponent>> replaceKitBom(
            @PathVariable Long kitItemId, @Valid @RequestBody KitBomRequest request) {
        moduleGuard.require(ModuleGuard.KITS);
        request.setKitItemId(kitItemId);
        return ResponseEntity.ok(kitBomService.replaceBom(request));
    }

    @PostMapping("/kits/{kitItemId}/assemble")
    public ResponseEntity<InventoryItem> assembleKit(
            @PathVariable Long kitItemId,
            @RequestParam int quantity,
            Authentication auth) {
        moduleGuard.require(ModuleGuard.KITS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(kitBomService.assemble(kitItemId, quantity, userId));
    }

    @GetMapping("/reports/valuation")
    public ResponseEntity<ValuationReportResponse> valuationReport() {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(valuationService.report());
    }

    @GetMapping("/reports/aging")
    public ResponseEntity<StockReportResponse> agingReport(
            @RequestParam(defaultValue = "90") int inactiveDays) {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(inventoryReportService.aging(inactiveDays));
    }

    @GetMapping("/reports/abc")
    public ResponseEntity<StockReportResponse> abcReport() {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(inventoryReportService.abcAnalysis());
    }

    @GetMapping("/reports/dead-stock")
    public ResponseEntity<StockReportResponse> deadStockReport(
            @RequestParam(defaultValue = "90") int inactiveDays) {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(inventoryReportService.deadStock(inactiveDays));
    }

    @GetMapping("/reports/reorder")
    public ResponseEntity<StockReportResponse> reorderReport() {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(inventoryReportService.reorderSuggestions());
    }

    @PostMapping("/replenishment/generate")
    public ResponseEntity<List<ReplenishmentSuggestion>> generateReplenishment() {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(replenishmentService.generate());
    }

    @GetMapping("/replenishment")
    public ResponseEntity<List<ReplenishmentSuggestion>> listReplenishment(
            @RequestParam(required = false) String status) {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(replenishmentService.list(status));
    }

    @PostMapping("/replenishment/{id}/approve")
    public ResponseEntity<ReplenishmentSuggestion> approveReplenishment(
            @PathVariable Long id,
            @RequestBody(required = false) ReplenishmentApproveRequest request,
            Authentication auth) {
        moduleGuard.require(ModuleGuard.REPORTS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        Long requisitionId = request != null ? request.getRequisitionId() : null;
        return ResponseEntity.ok(replenishmentService.approve(id, userId, requisitionId));
    }

    @PostMapping("/replenishment/{id}/link-requisition")
    public ResponseEntity<ReplenishmentSuggestion> linkReplenishmentRequisition(
            @PathVariable Long id, @RequestBody ReplenishmentApproveRequest request) {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(replenishmentService.linkRequisition(id, request.getRequisitionId()));
    }

    @PostMapping("/replenishment/{id}/dismiss")
    public ResponseEntity<ReplenishmentSuggestion> dismissReplenishment(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.REPORTS);
        return ResponseEntity.ok(replenishmentService.dismiss(id));
    }

    @GetMapping("/returns")
    public ResponseEntity<List<ReturnResponse>> listReturns() {
        moduleGuard.require(ModuleGuard.RETURNS);
        return ResponseEntity.ok(returnService.list());
    }

    @PostMapping("/returns")
    public ResponseEntity<ReturnResponse> createReturn(
            @Valid @RequestBody ReturnRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.RETURNS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(returnService.create(request, userId));
    }

    @GetMapping("/returns/{id}")
    public ResponseEntity<ReturnResponse> getReturn(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.RETURNS);
        return ResponseEntity.ok(returnService.get(id));
    }

    @PostMapping("/returns/{id}/receive")
    public ResponseEntity<ReturnResponse> receiveReturn(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.RETURNS);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(returnService.receive(id, userId));
    }

    @PostMapping("/returns/{id}/cancel")
    public ResponseEntity<ReturnResponse> cancelReturn(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.RETURNS);
        return ResponseEntity.ok(returnService.cancel(id));
    }

    @GetMapping("/items/{itemId}/attributes")
    public ResponseEntity<java.util.Map<String, Object>> getItemAttributes(@PathVariable Long itemId) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        return ResponseEntity.ok(attributeValueService.getItemAttributes(itemId));
    }

    @PutMapping("/items/{itemId}/attributes")
    public ResponseEntity<java.util.Map<String, Object>> setItemAttributes(
            @PathVariable Long itemId, @Valid @RequestBody ItemAttributesRequest request) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        return ResponseEntity.ok(attributeValueService.setItemAttributes(itemId, request.getAttributes()));
    }

    @GetMapping("/locations/{locationId}/attributes")
    public ResponseEntity<java.util.Map<String, Object>> getLocationAttributes(@PathVariable Long locationId) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        return ResponseEntity.ok(attributeValueService.getLocationAttributes(locationId));
    }

    @PutMapping("/locations/{locationId}/attributes")
    public ResponseEntity<java.util.Map<String, Object>> setLocationAttributes(
            @PathVariable Long locationId, @Valid @RequestBody ItemAttributesRequest request) {
        moduleGuard.require(ModuleGuard.ATTRIBUTES);
        return ResponseEntity.ok(attributeValueService.setLocationAttributes(locationId, request.getAttributes()));
    }

    @GetMapping("/warehouse/putaway-suggestion")
    public ResponseEntity<PutawaySuggestionResponse> putawaySuggestion(
            @RequestParam String itemCode) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.suggestPutaway(itemCode));
    }

    @GetMapping("/warehouse/waves")
    public ResponseEntity<List<PickWave>> listWaves() {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.listWaves());
    }

    @PostMapping("/warehouse/waves")
    public ResponseEntity<PickWave> createWave(
            @Valid @RequestBody WaveRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseDepthService.createWave(request, userId));
    }

    @GetMapping("/warehouse/waves/{id}/lines")
    public ResponseEntity<List<PickWaveLine>> waveLines(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.waveLines(id));
    }

    @PostMapping("/warehouse/waves/{id}/execute")
    public ResponseEntity<PickWave> executeWave(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseDepthService.executeWave(id, userId));
    }

    @PostMapping("/warehouse/waves/{id}/cancel")
    public ResponseEntity<PickWave> cancelWave(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.cancelWave(id));
    }

    @PostMapping("/warehouse/waves/{id}/pack")
    public ResponseEntity<PackOrder> packFromWave(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseDepthService.createPackFromWave(id, userId));
    }

    @GetMapping("/warehouse/packs")
    public ResponseEntity<List<PackOrder>> listPacks() {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.listPacks());
    }

    @GetMapping("/warehouse/packs/{id}/lines")
    public ResponseEntity<List<PackOrderLine>> packLines(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.packLines(id));
    }

    @PostMapping("/warehouse/packs/{id}/lines/confirm")
    public ResponseEntity<PackOrder> confirmPackLine(
            @PathVariable Long id, @RequestBody PackLineConfirmRequest request) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.confirmPackLine(id, request));
    }

    @PostMapping("/warehouse/packs/{id}/pack")
    public ResponseEntity<PackOrder> markPacked(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseDepthService.markPacked(id));
    }

    @PostMapping("/warehouse/packs/{id}/ship")
    public ResponseEntity<PackOrder> shipPack(
            @PathVariable Long id,
            @RequestBody(required = false) PackShipRequest request,
            Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseDepthService.shipPack(id, request, userId));
    }

    @GetMapping("/warehouse/tasks")
    public ResponseEntity<List<WarehouseTask>> listTasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long assignedTo) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseTaskService.list(status, assignedTo));
    }

    @PostMapping("/warehouse/tasks")
    public ResponseEntity<WarehouseTask> createTask(
            @Valid @RequestBody WarehouseTaskRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseTaskService.create(request, userId));
    }

    @PostMapping("/warehouse/waves/{id}/tasks")
    public ResponseEntity<List<WarehouseTask>> createTasksFromWave(
            @PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseTaskService.createPickTasksFromWave(id, userId));
    }

    @PostMapping("/warehouse/tasks/{id}/assign")
    public ResponseEntity<WarehouseTask> assignTask(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseTaskService.assign(id, userId));
    }

    @PostMapping("/warehouse/tasks/{id}/start")
    public ResponseEntity<WarehouseTask> startTask(@PathVariable Long id, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseTaskService.start(id, userId));
    }

    @PostMapping("/warehouse/tasks/{id}/complete")
    public ResponseEntity<WarehouseTask> completeTask(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseTaskService.complete(id));
    }

    @PostMapping("/warehouse/tasks/{id}/cancel")
    public ResponseEntity<WarehouseTask> cancelTask(@PathVariable Long id) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseTaskService.cancel(id));
    }

    @GetMapping("/warehouse/handling-units")
    public ResponseEntity<List<HandlingUnit>> listHandlingUnits() {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(handlingUnitService.list());
    }

    @PostMapping("/warehouse/handling-units")
    public ResponseEntity<HandlingUnit> createHandlingUnit(@Valid @RequestBody HandlingUnitRequest request) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(handlingUnitService.create(request));
    }

    @PostMapping("/warehouse/handling-units/{id}/attach-pack")
    public ResponseEntity<HandlingUnit> attachHuToPack(
            @PathVariable Long id, @RequestParam Long packId) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(handlingUnitService.attachToPack(id, packId));
    }

    @PostMapping("/warehouse/rf/scan")
    public ResponseEntity<RfScanResponse> rfScan(
            @RequestBody RfScanRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(rfWorkflowService.scan(request, userId));
    }

    @GetMapping("/outbox")
    public ResponseEntity<List<OutboxEvent>> listOutbox(
            @RequestParam(defaultValue = "FAILED") String status) {
        return ResponseEntity.ok(outboxService.listByStatus(status));
    }

    @GetMapping("/outbox/counts")
    public ResponseEntity<Map<String, Long>> outboxCounts() {
        return ResponseEntity.ok(outboxService.statusCounts());
    }

    @PostMapping("/outbox/{id}/retry")
    public ResponseEntity<OutboxEvent> retryOutbox(@PathVariable Long id) {
        return ResponseEntity.ok(outboxService.retry(id));
    }

    @PostMapping("/warehouse/receive")
    public ResponseEntity<StockMovement> warehouseReceive(
            @Valid @RequestBody WarehouseReceiveRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseService.receive(request, userId));
    }

    @PostMapping("/warehouse/putaway")
    public ResponseEntity<StockMovement> warehousePutaway(
            @Valid @RequestBody PutawayRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseService.putaway(request, userId));
    }

    @PostMapping("/warehouse/pick")
    public ResponseEntity<StockMovement> warehousePick(
            @Valid @RequestBody PickRequest request, Authentication auth) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        Long userId = auth != null && auth.getPrincipal() instanceof Long l ? l : null;
        return ResponseEntity.ok(warehouseService.pick(request, userId));
    }

    @GetMapping("/warehouse/lookup/{barcode}")
    public ResponseEntity<BarcodeLookupResponse> barcodeLookup(@PathVariable String barcode) {
        moduleGuard.require(ModuleGuard.WAREHOUSE);
        return ResponseEntity.ok(warehouseService.lookup(barcode));
    }

    @GetMapping("/items/{itemId}/positions")
    public ResponseEntity<List<StockPositionResponse>> itemPositions(@PathVariable Long itemId) {
        return ResponseEntity.ok(warehouseService.positionsForItem(itemId));
    }

    @GetMapping("/locations/{locationId}/positions")
    public ResponseEntity<List<StockPositionResponse>> locationPositions(@PathVariable Long locationId) {
        return ResponseEntity.ok(warehouseService.positionsForLocation(locationId));
    }
}
