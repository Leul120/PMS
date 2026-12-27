package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.ErpConnectionRequest;
import com.procurement.procurementservice.dto.ErpConnectionResponse;
import com.procurement.procurementservice.dto.ErpExportJobResponse;
import com.procurement.procurementservice.dto.ErpTestResult;
import com.procurement.procurementservice.service.ErpConnectionService;
import com.procurement.procurementservice.service.ErpExportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/procurement/integrations/erp")
@RequiredArgsConstructor
public class ErpIntegrationController {

    private final ErpConnectionService connectionService;
    private final ErpExportService exportService;

    @GetMapping("/connection")
    public ResponseEntity<?> getConnection() {
        return connectionService.getConnection()
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.ok(Map.of("configured", false)));
    }

    @PutMapping("/connection")
    public ResponseEntity<ErpConnectionResponse> upsertConnection(
            @Valid @RequestBody ErpConnectionRequest request) {
        return ResponseEntity.ok(connectionService.upsert(request));
    }

    @PostMapping("/connection/test")
    public ResponseEntity<ErpTestResult> testConnection() {
        return ResponseEntity.ok(connectionService.testConnection());
    }

    @GetMapping("/exports")
    public ResponseEntity<List<ErpExportJobResponse>> listExports(
            @RequestParam(required = false) Long poId) {
        return ResponseEntity.ok(exportService.listJobs(poId));
    }

    @GetMapping("/exports/{jobId}")
    public ResponseEntity<ErpExportJobResponse> getExport(@PathVariable Long jobId) {
        return ResponseEntity.ok(exportService.getJob(jobId));
    }

    @PostMapping("/exports/po/{poId}")
    public ResponseEntity<ErpExportJobResponse> pushPo(@PathVariable Long poId) {
        return ResponseEntity.ok(exportService.pushPo(poId));
    }

    @GetMapping("/exports/po/{poId}/latest")
    public ResponseEntity<?> latestForPo(@PathVariable Long poId) {
        return exportService.latestForPo(poId)
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.ok(Map.of("status", "NONE")));
    }
}
