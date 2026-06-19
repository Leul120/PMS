package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.WorkflowContextDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionRequest;
import com.procurement.procurementservice.service.WorkflowEngineService;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/procurement/workflows")
@RequiredArgsConstructor
public class WorkflowAdminController {

    private final WorkflowEngineService workflowEngineService;

    @GetMapping
    public ResponseEntity<List<WorkflowDefinitionDto>> list() {
        Long tenantId = TenantContext.requireCurrentTenant();
        workflowEngineService.seedDefaultsForTenant(tenantId);
        return ResponseEntity.ok(workflowEngineService.listDefinitions(tenantId));
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<WorkflowDefinitionDto> upsert(@RequestBody WorkflowDefinitionRequest request) {
        return ResponseEntity.ok(workflowEngineService.upsertDefinition(
            TenantContext.requireCurrentTenant(), request));
    }

    @GetMapping("/context")
    public ResponseEntity<WorkflowContextDto> context(
            @RequestParam String entityType,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(required = false) Integer currentLevel) {
        return ResponseEntity.ok(workflowEngineService.buildContext(
            TenantContext.requireCurrentTenant(), entityType, amount, currentLevel));
    }
}
