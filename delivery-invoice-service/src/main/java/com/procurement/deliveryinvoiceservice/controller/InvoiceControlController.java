package com.procurement.deliveryinvoiceservice.controller;

import com.procurement.deliveryinvoiceservice.dto.*;
import com.procurement.deliveryinvoiceservice.entity.*;
import com.procurement.deliveryinvoiceservice.service.InvoiceControlService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/invoice-controls")
@RequiredArgsConstructor
public class InvoiceControlController {
    private final InvoiceControlService service;

    @GetMapping("/policy")
    public ResponseEntity<InvoiceControlPolicy> getPolicy() {
        return ResponseEntity.ok(service.getPolicy());
    }

    @PutMapping("/policy")
    public ResponseEntity<InvoiceControlPolicy> updatePolicy(@Valid @RequestBody InvoiceControlPolicyRequest request) {
        return ResponseEntity.ok(service.updatePolicy(request, currentUserId()));
    }

    @GetMapping("/approval-rules")
    public ResponseEntity<List<InvoiceApprovalRule>> listRules() {
        return ResponseEntity.ok(service.listRules());
    }

    @PostMapping("/approval-rules")
    public ResponseEntity<InvoiceApprovalRule> createRule(@Valid @RequestBody InvoiceApprovalRuleRequest request) {
        return ResponseEntity.ok(service.createRule(request));
    }

    @DeleteMapping("/approval-rules/{ruleId}")
    public ResponseEntity<Void> deactivateRule(@PathVariable Long ruleId) {
        service.deactivateRule(ruleId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/accounting-periods")
    public ResponseEntity<List<AccountingPeriod>> listPeriods() {
        return ResponseEntity.ok(service.listPeriods());
    }

    @PostMapping("/accounting-periods")
    public ResponseEntity<AccountingPeriod> createPeriod(@Valid @RequestBody AccountingPeriodRequest request) {
        return ResponseEntity.ok(service.createPeriod(request, currentUserId()));
    }

    @PostMapping("/accounting-periods/{periodId}/status")
    public ResponseEntity<AccountingPeriod> setPeriodStatus(@PathVariable Long periodId, @RequestParam String status) {
        return ResponseEntity.ok(service.setPeriodStatus(periodId, status, currentUserId()));
    }

    @GetMapping("/delegations")
    public ResponseEntity<List<InvoiceApprovalDelegation>> listDelegations() {
        return ResponseEntity.ok(service.listDelegations());
    }

    @PostMapping("/delegations")
    public ResponseEntity<InvoiceApprovalDelegation> createDelegation(@Valid @RequestBody InvoiceDelegationRequest request) {
        return ResponseEntity.ok(service.createDelegation(request));
    }

    @DeleteMapping("/delegations/{delegationId}")
    public ResponseEntity<Void> deactivateDelegation(@PathVariable Long delegationId) {
        service.deactivateDelegation(delegationId);
        return ResponseEntity.noContent().build();
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getPrincipal() == null) return null;
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long id) return id;
        try { return Long.valueOf(principal.toString()); }
        catch (NumberFormatException ignored) { return null; }
    }
}
