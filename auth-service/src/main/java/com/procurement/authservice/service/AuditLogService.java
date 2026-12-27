package com.procurement.authservice.service;

import com.procurement.authservice.dto.AuditLogResponse;
import com.procurement.authservice.entity.AuditLog;
import com.procurement.authservice.infrastructure.cache.AuthCacheNames;
import com.procurement.authservice.repository.AuditLogRepository;
import com.procurement.authservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {
    
    private final AuditLogRepository auditLogRepository;
    
    @CacheEvict(value = "auditLogs", allEntries = true)
    @Transactional
    public void logAction(String actionType, String entityAffected, String oldValue,
                          String newValue, Long userId) {
        Long tenantId = TenantContext.getCurrentTenant();
        AuditLog auditLog = new AuditLog();
        auditLog.setTenantId(tenantId != null ? tenantId : 1L);
        auditLog.setActionType(actionType);
        auditLog.setEntityAffected(entityAffected);
        auditLog.setOldValue(oldValue);
        auditLog.setNewValue(newValue);
        auditLog.setUserId(userId);
        auditLog.setTimestamp(LocalDateTime.now());

        auditLogRepository.save(auditLog);
        log.info("Audit log created: {} on {} by user {}", actionType, entityAffected, userId);
    }

    @Cacheable(value = "auditLogs", key = "'all'", sync = true)
    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAllAuditLogs() {
        return searchAuditLogs(null, null, null);
    }

    /**
     * Filtered audit trail. Blank filters fall back to the recent top-100 list.
     * Results are capped at 200 rows.
     */
    @Transactional(readOnly = true)
    public List<AuditLogResponse> searchAuditLogs(String actionType, String entityAffected, String q) {
        Long tenantId = TenantContext.getCurrentTenant();
        String action = blankToNull(actionType);
        String entity = blankToNull(entityAffected);
        String query = blankToNull(q);

        if (action == null && entity == null && query == null) {
            if (tenantId != null) {
                return auditLogRepository.findTop100ByTenantIdOrderByTimestampDesc(tenantId)
                    .stream().map(this::mapToResponse).collect(Collectors.toList());
            }
            return auditLogRepository.findTop100ByOrderByTimestampDesc()
                .stream().map(this::mapToResponse).collect(Collectors.toList());
        }

        return auditLogRepository.search(tenantId, action, entity, query).stream()
            .limit(200)
            .map(this::mapToResponse)
            .collect(Collectors.toList());
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Cacheable(value = "auditLogs", key = "'user:' + #userId", sync = true)
    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAuditLogsByUser(Long userId) {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId != null) {
            return auditLogRepository.findByTenantIdAndUserIdOrderByTimestampDesc(tenantId, userId)
                .stream().map(this::mapToResponse).collect(Collectors.toList());
        }
        return auditLogRepository.findByUserIdOrderByTimestampDesc(userId)
            .stream()
            .map(this::mapToResponse)
            .collect(Collectors.toList());
    }
    
    private AuditLogResponse mapToResponse(AuditLog log) {
        return AuditLogResponse.builder()
            .logId(log.getLogId())
            .actionType(log.getActionType())
            .entityAffected(log.getEntityAffected())
            .timestamp(log.getTimestamp())
            .oldValue(log.getOldValue())
            .newValue(log.getNewValue())
            .userId(log.getUserId())
            .build();
    }
}
