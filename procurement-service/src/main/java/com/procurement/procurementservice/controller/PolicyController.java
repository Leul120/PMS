package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.PolicyRuleRequest;
import com.procurement.procurementservice.dto.PolicyRuleResponse;
import com.procurement.procurementservice.service.PolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/procurement/policies")
@RequiredArgsConstructor
public class PolicyController {

    private final PolicyService policyService;

    @GetMapping
    public ResponseEntity<List<PolicyRuleResponse>> list(
            @RequestParam(defaultValue = "true") boolean activeOnly) {
        return ResponseEntity.ok(policyService.list(activeOnly));
    }

    @PostMapping
    public ResponseEntity<PolicyRuleResponse> create(@Valid @RequestBody PolicyRuleRequest request) {
        return ResponseEntity.ok(policyService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PolicyRuleResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody PolicyRuleRequest request) {
        return ResponseEntity.ok(policyService.update(id, request));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        policyService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
