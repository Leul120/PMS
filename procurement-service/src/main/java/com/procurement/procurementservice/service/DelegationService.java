package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.DelegationRequest;
import com.procurement.procurementservice.dto.DelegationResponse;
import com.procurement.procurementservice.entity.ApprovalDelegation;
import com.procurement.procurementservice.repository.ApprovalDelegationRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DelegationService {

    private final ApprovalDelegationRepository delegationRepository;

    @Transactional(readOnly = true)
    public List<DelegationResponse> list(Long tenantId) {
        return delegationRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public DelegationResponse create(DelegationRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (request.getDelegatorUserId().equals(request.getDelegateUserId())) {
            throw new RuntimeException("Cannot delegate approval to yourself");
        }
        ApprovalDelegation d = new ApprovalDelegation();
        d.setTenantId(tenantId);
        d.setDelegatorUserId(request.getDelegatorUserId());
        d.setDelegateUserId(request.getDelegateUserId());
        d.setDelegatedRole(request.getDelegatedRole().trim().toUpperCase());
        d.setEntityType(blankToNull(request.getEntityType()));
        d.setStartsAt(request.getStartsAt());
        d.setEndsAt(request.getEndsAt());
        d.setNotes(request.getNotes());
        d.setActive(true);
        d.setCreatedAt(LocalDateTime.now());
        return toResponse(delegationRepository.save(d));
    }

    @Transactional
    public DelegationResponse deactivate(Long id) {
        ApprovalDelegation d = delegationRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Delegation not found"));
        d.setActive(false);
        return toResponse(delegationRepository.save(d));
    }

    /** True when the user may exercise {@code role} via an active delegation. */
    @Transactional(readOnly = true)
    public boolean canActAsRole(Long tenantId, Long userId, String role, String entityType) {
        if (userId == null || role == null || role.isBlank()) return false;
        return !delegationRepository.findActiveForDelegate(
            tenantId, userId, role.trim(), entityType, LocalDateTime.now()).isEmpty();
    }

    private DelegationResponse toResponse(ApprovalDelegation d) {
        return DelegationResponse.builder()
            .id(d.getId())
            .delegatorUserId(d.getDelegatorUserId())
            .delegateUserId(d.getDelegateUserId())
            .delegatedRole(d.getDelegatedRole())
            .entityType(d.getEntityType())
            .startsAt(d.getStartsAt())
            .endsAt(d.getEndsAt())
            .active(d.isActive())
            .notes(d.getNotes())
            .createdAt(d.getCreatedAt())
            .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase();
    }
}
