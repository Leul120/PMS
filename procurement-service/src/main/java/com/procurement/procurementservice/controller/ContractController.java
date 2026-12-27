package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.ContractAmendRequest;
import com.procurement.procurementservice.dto.ContractAmendmentResponse;
import com.procurement.procurementservice.dto.ContractRequest;
import com.procurement.procurementservice.dto.ContractResponse;
import com.procurement.procurementservice.service.ContractService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/procurement/contracts")
@RequiredArgsConstructor
public class ContractController {

    private final ContractService contractService;

    @GetMapping
    public ResponseEntity<List<ContractResponse>> list(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(contractService.list(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ContractResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.get(id));
    }

    @GetMapping("/{id}/amendments")
    public ResponseEntity<List<ContractAmendmentResponse>> listAmendments(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.listAmendments(id));
    }

    @PostMapping
    public ResponseEntity<ContractResponse> create(@Valid @RequestBody ContractRequest request) {
        return ResponseEntity.ok(contractService.create(request, currentUserId()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ContractResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ContractRequest request) {
        return ResponseEntity.ok(contractService.update(id, request));
    }

    @PostMapping("/{id}/amend")
    public ResponseEntity<ContractResponse> amend(
            @PathVariable Long id,
            @Valid @RequestBody ContractAmendRequest request) {
        return ResponseEntity.ok(contractService.amend(id, request, currentUserId()));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<ContractResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.activate(id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ContractResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(contractService.cancel(id));
    }

    private Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
