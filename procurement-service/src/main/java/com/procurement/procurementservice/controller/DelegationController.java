package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.DelegationRequest;
import com.procurement.procurementservice.dto.DelegationResponse;
import com.procurement.procurementservice.service.DelegationService;
import com.procurement.procurementservice.tenant.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/procurement/delegations")
@RequiredArgsConstructor
public class DelegationController {

    private final DelegationService delegationService;

    @GetMapping
    public ResponseEntity<List<DelegationResponse>> list() {
        return ResponseEntity.ok(delegationService.list(TenantContext.requireCurrentTenant()));
    }

    @PostMapping
    public ResponseEntity<DelegationResponse> create(@Valid @RequestBody DelegationRequest request) {
        return ResponseEntity.ok(delegationService.create(request));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<DelegationResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(delegationService.deactivate(id));
    }
}
