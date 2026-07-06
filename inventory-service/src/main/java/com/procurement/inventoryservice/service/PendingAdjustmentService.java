package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.dto.ApproveAdjustmentRequest;
import com.procurement.inventoryservice.dto.PendingAdjustmentResponse;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.PendingAdjustment;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.PendingAdjustmentRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class PendingAdjustmentService {

    private final PendingAdjustmentRepository pendingAdjustmentRepository;
    private final InventoryRepository inventoryRepository;
    private final MovementService movementService;

    @Value("${PROCUREMENT_SERVICE_URL:http://procurement-service:8084}")
    private String procurementServiceUrl;

    @Transactional(readOnly = true)
    public Page<PendingAdjustmentResponse> list(String statusFilter, int page, int size) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Page<PendingAdjustment> result;
        if (statusFilter != null && !"ALL".equalsIgnoreCase(statusFilter)) {
            result = pendingAdjustmentRepository.findByTenantIdAndStatus(
                tenantId, statusFilter.toUpperCase(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        } else {
            result = pendingAdjustmentRepository.findByTenantId(
                tenantId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        }
        return result.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public long countPending() {
        Long tenantId = TenantContext.requireCurrentTenant();
        return pendingAdjustmentRepository.countByTenantIdAndStatus(tenantId, "PENDING");
    }

    @Transactional
    public PendingAdjustmentResponse resolve(Long id, ApproveAdjustmentRequest request, String authHeader) {
        Long tenantId = TenantContext.requireCurrentTenant();
        PendingAdjustment pa = pendingAdjustmentRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("Pending adjustment not found: " + id));

        if (!"PENDING".equals(pa.getStatus())) {
            throw new InventoryException("Adjustment already resolved: " + pa.getStatus());
        }

        String decision = request.getDecision() != null ? request.getDecision().toUpperCase() : "";
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new InventoryException("Decision must be APPROVED or REJECTED");
        }

        String approverRole = extractUserRole();
        Long approverId = extractUserId();
        int currentLevel = pa.getCurrentApprovalLevel() != null && pa.getCurrentApprovalLevel() > 0
            ? pa.getCurrentApprovalLevel() : 1;

        if (!"SUPER_ADMIN".equalsIgnoreCase(approverRole)
                && pa.getRequiredApproverRole() != null
                && !pa.getRequiredApproverRole().equalsIgnoreCase(approverRole)) {
            throw new InventoryException("Your role (" + approverRole
                + ") cannot approve this. Required: " + pa.getRequiredApproverRole()
                + " (level " + currentLevel + ")");
        }

        if ("REJECTED".equals(decision)) {
            pa.setStatus("REJECTED");
            pa.setRejectionReason(request.getRejectionReason());
            pa.setApprovedByUserId(approverId);
            pa.setApprovedByRole(approverRole);
            pa.setResolvedAt(LocalDateTime.now());
            pendingAdjustmentRepository.save(pa);
            log.info("Rejected pending adjustment {}: {}", pa.getId(), request.getRejectionReason());
            return toResponse(pa);
        }

        boolean sequential = "SEQUENTIAL".equalsIgnoreCase(pa.getApprovalMode());
        int maxLevel = pa.getRequiredMaxLevel() != null ? pa.getRequiredMaxLevel() : 1;

        if (sequential && currentLevel < maxLevel
                && !"SUPER_ADMIN".equalsIgnoreCase(approverRole)) {
            int nextLevel = currentLevel + 1;
            pa.setCurrentApprovalLevel(nextLevel);
            String nextRole = fetchRequiredRole(authHeader, Math.abs(pa.getQuantityChange()), nextLevel);
            if (nextRole != null) pa.setRequiredApproverRole(nextRole);
            pendingAdjustmentRepository.save(pa);
            log.info("Pending adjustment {} advanced to level {}/{} — next approver {}",
                pa.getId(), nextLevel, maxLevel, pa.getRequiredApproverRole());
            return toResponse(pa);
        }

        // Final approval (or TIER / admin override)
        pa.setStatus("APPROVED");
        pa.setApprovedByUserId(approverId);
        pa.setApprovedByRole(approverRole);
        pa.setResolvedAt(LocalDateTime.now());
        pendingAdjustmentRepository.save(pa);

        InventoryItem item = inventoryRepository.findById(pa.getInventoryItemId())
            .orElseThrow(() -> new InventoryException("Inventory item not found: " + pa.getInventoryItemId()));
        movementService.adjust(item, pa.getQuantityChange(), pa.getReasonCode(),
            pa.getNotes(),
            pa.getLocationId() != null ? pa.getLocationId() : item.getLocationId(),
            null, ReferenceType.MANUAL.name(), null, null, null);
        log.info("Approved pending adjustment {} — applied qty {} to item {}",
            pa.getId(), pa.getQuantityChange(), item.getItemCode());

        return toResponse(pa);
    }

    private String fetchRequiredRole(String authHeader, int impactAmount, int level) {
        if (authHeader == null || authHeader.isBlank()) return null;
        try {
            WebClient webClient = WebClient.builder().baseUrl(procurementServiceUrl).build();
            Map<String, Object> ctx = webClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/api/procurement/workflows/context")
                    .queryParam("entityType", "INVENTORY_ADJUSTMENT")
                    .queryParam("amount", BigDecimal.valueOf(impactAmount))
                    .queryParam("currentLevel", level)
                    .build())
                .header("Authorization", authHeader)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
            if (ctx == null) return null;
            Object role = ctx.get("requiredApproverRole");
            return role != null ? role.toString() : null;
        } catch (Exception e) {
            log.warn("Could not resolve next approver role: {}", e.getMessage());
            return null;
        }
    }

    private PendingAdjustmentResponse toResponse(PendingAdjustment pa) {
        return PendingAdjustmentResponse.builder()
            .id(pa.getId())
            .inventoryItemId(pa.getInventoryItemId())
            .itemCode(pa.getItemCode())
            .itemName(pa.getItemName())
            .quantityChange(pa.getQuantityChange())
            .reasonCode(pa.getReasonCode())
            .notes(pa.getNotes())
            .locationId(pa.getLocationId())
            .status(pa.getStatus())
            .approvalMode(pa.getApprovalMode())
            .currentApprovalLevel(pa.getCurrentApprovalLevel())
            .requiredMaxLevel(pa.getRequiredMaxLevel())
            .requiredApproverRole(pa.getRequiredApproverRole())
            .requestedByUserId(pa.getRequestedByUserId())
            .requestedByRole(pa.getRequestedByRole())
            .approvedByUserId(pa.getApprovedByUserId())
            .approvedByRole(pa.getApprovedByRole())
            .rejectionReason(pa.getRejectionReason())
            .createdAt(pa.getCreatedAt())
            .resolvedAt(pa.getResolvedAt())
            .build();
    }

    private String extractUserRole() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) return "";
        return auth.getAuthorities().stream()
            .findFirst()
            .map(a -> a.getAuthority().replace("ROLE_", ""))
            .orElse("");
    }

    private Long extractUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Long l) return l;
        return null;
    }
}
