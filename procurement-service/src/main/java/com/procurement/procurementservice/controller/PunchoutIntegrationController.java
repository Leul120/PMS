package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.ErpTestResult;
import com.procurement.procurementservice.dto.PunchoutSupplierConnectionRequest;
import com.procurement.procurementservice.dto.PunchoutSupplierConnectionResponse;
import com.procurement.procurementservice.service.PunchoutSupplierConnectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/procurement/integrations/punchout")
@RequiredArgsConstructor
public class PunchoutIntegrationController {

    private final PunchoutSupplierConnectionService connectionService;

    @GetMapping("/connection")
    public ResponseEntity<?> getConnection() {
        return connectionService.getConnection()
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.ok(Map.of("configured", false)));
    }

    @PutMapping("/connection")
    public ResponseEntity<PunchoutSupplierConnectionResponse> upsertConnection(
            @Valid @RequestBody PunchoutSupplierConnectionRequest request) {
        return ResponseEntity.ok(connectionService.upsert(request));
    }

    @PostMapping("/connection/test")
    public ResponseEntity<ErpTestResult> testConnection() {
        return ResponseEntity.ok(connectionService.testConnection());
    }
}
