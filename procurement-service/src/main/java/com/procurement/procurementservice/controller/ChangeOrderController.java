package com.procurement.procurementservice.controller;

import com.procurement.procurementservice.dto.ChangeOrderRequest;
import com.procurement.procurementservice.dto.ChangeOrderResponse;
import com.procurement.procurementservice.dto.RejectRequest;
import com.procurement.procurementservice.service.ChangeOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/procurement")
@RequiredArgsConstructor
public class ChangeOrderController {

    private final ChangeOrderService changeOrderService;

    @GetMapping("/purchase-orders/{poId}/change-orders")
    public ResponseEntity<List<ChangeOrderResponse>> listForPo(@PathVariable Long poId) {
        return ResponseEntity.ok(changeOrderService.listForPo(poId));
    }

    @GetMapping("/change-orders/pending")
    public ResponseEntity<List<ChangeOrderResponse>> listPending() {
        return ResponseEntity.ok(changeOrderService.listPending());
    }

    @GetMapping("/change-orders/{id}")
    public ResponseEntity<ChangeOrderResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(changeOrderService.get(id));
    }

    @PostMapping("/purchase-orders/{poId}/change-orders")
    public ResponseEntity<ChangeOrderResponse> create(
            @PathVariable Long poId,
            @Valid @RequestBody ChangeOrderRequest request) {
        return ResponseEntity.ok(changeOrderService.create(poId, request, currentUserId()));
    }

    @PostMapping("/change-orders/{id}/submit")
    public ResponseEntity<ChangeOrderResponse> submit(@PathVariable Long id) {
        return ResponseEntity.ok(changeOrderService.submit(id, currentUserId()));
    }

    @PostMapping("/change-orders/{id}/approve")
    public ResponseEntity<ChangeOrderResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(changeOrderService.approve(id, currentUserId(), currentUserRole()));
    }

    @PostMapping("/change-orders/{id}/reject")
    public ResponseEntity<ChangeOrderResponse> reject(
            @PathVariable Long id,
            @RequestBody(required = false) RejectRequest request) {
        return ResponseEntity.ok(changeOrderService.reject(
            id, currentUserId(), request != null ? request.getComments() : null));
    }

    private Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    private String currentUserRole() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .filter(a -> a != null && a.startsWith("ROLE_"))
            .map(a -> a.substring("ROLE_".length()))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.FORBIDDEN, "No role on authentication token"));
    }
}
