package com.procurement.inventoryservice.controller;

import com.procurement.inventoryservice.dto.ApproveAdjustmentRequest;
import com.procurement.inventoryservice.dto.PendingAdjustmentResponse;
import com.procurement.inventoryservice.service.PendingAdjustmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/inventory/adjustments")
@RequiredArgsConstructor
public class PendingAdjustmentController {

    private final PendingAdjustmentService pendingAdjustmentService;

    @GetMapping("/pending")
    public ResponseEntity<Page<PendingAdjustmentResponse>> listPending(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(pendingAdjustmentService.list(status, page, size));
    }

    @GetMapping("/pending/count")
    public ResponseEntity<Map<String, Long>> countPending() {
        return ResponseEntity.ok(Map.of("count", pendingAdjustmentService.countPending()));
    }

    @PostMapping("/pending/{id}/resolve")
    public ResponseEntity<PendingAdjustmentResponse> resolve(
            @PathVariable Long id,
            @RequestBody ApproveAdjustmentRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        return ResponseEntity.ok(pendingAdjustmentService.resolve(
            id, request, httpRequest != null ? httpRequest.getHeader("Authorization") : null));
    }
}
