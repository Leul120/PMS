package com.procurement.procurementservice.service;

import com.procurement.procurementservice.entity.IdempotencyRecord;
import com.procurement.procurementservice.repository.IdempotencyRecordRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class IdempotencyService {

    private final IdempotencyRecordRepository repository;

    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> find(String key, String routeHash) {
        if (!StringUtils.hasText(key) || !StringUtils.hasText(routeHash)) return Optional.empty();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) return Optional.empty();
        return repository.findByTenantIdAndIdempotencyKeyAndRouteHash(
            tenantId, key.trim(), routeHash);
    }

    @Transactional
    public IdempotencyRecord save(String key, String routeHash, int statusCode, String body, String contentType) {
        Long tenantId = TenantContext.requireCurrentTenant();
        IdempotencyRecord record = new IdempotencyRecord();
        record.setTenantId(tenantId);
        record.setIdempotencyKey(key.trim());
        record.setRouteHash(routeHash);
        record.setStatusCode(statusCode);
        record.setResponseBody(body != null ? body : "");
        record.setContentType(StringUtils.hasText(contentType) ? contentType : "application/json");
        try {
            return repository.save(record);
        } catch (DataIntegrityViolationException e) {
            // Concurrent first-write: return the winner's stored response.
            return repository.findByTenantIdAndIdempotencyKeyAndRouteHash(tenantId, key.trim(), routeHash)
                .orElseThrow(() -> e);
        }
    }

    public static String routeHash(String method, String path) {
        String p = path != null ? path : "";
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        // Normalize trailing slash except root
        if (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return (method != null ? method.toUpperCase() : "POST") + ":" + p;
    }

    /** Create endpoints that honor Idempotency-Key. */
    public static boolean isIdempotentCreateRoute(String method, String path) {
        if (!"POST".equalsIgnoreCase(method) || path == null) return false;
        String p = path;
        int q = p.indexOf('?');
        if (q >= 0) p = p.substring(0, q);
        if (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return "/api/procurement/requisitions".equals(p)
            || "/api/purchase-orders".equals(p)
            || "/api/procurement/contracts".equals(p);
    }
}
