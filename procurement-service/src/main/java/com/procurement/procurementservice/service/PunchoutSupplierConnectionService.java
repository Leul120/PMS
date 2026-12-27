package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.ErpTestResult;
import com.procurement.procurementservice.dto.PunchoutSupplierConnectionRequest;
import com.procurement.procurementservice.dto.PunchoutSupplierConnectionResponse;
import com.procurement.procurementservice.entity.PunchoutSupplierConnection;
import com.procurement.procurementservice.repository.PunchoutSupplierConnectionRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PunchoutSupplierConnectionService {

    private final PunchoutSupplierConnectionRepository connectionRepository;
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    @Transactional(readOnly = true)
    public Optional<PunchoutSupplierConnectionResponse> getConnection() {
        return connectionRepository.findByTenantId(requireTenant()).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<PunchoutSupplierConnection> findEntity() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) return Optional.empty();
        return connectionRepository.findByTenantId(tenantId);
    }

    @Transactional(readOnly = true)
    public Optional<PunchoutSupplierConnection> findEntityForTenant(Long tenantId) {
        if (tenantId == null) return Optional.empty();
        return connectionRepository.findByTenantId(tenantId);
    }

    @Transactional
    public PunchoutSupplierConnectionResponse upsert(PunchoutSupplierConnectionRequest request) {
        Long tenantId = requireTenant();
        PunchoutSupplierConnection conn = connectionRepository.findByTenantId(tenantId)
            .orElseGet(PunchoutSupplierConnection::new);
        if (conn.getId() == null) {
            conn.setTenantId(tenantId);
            conn.setCreatedAt(LocalDateTime.now());
        }
        conn.setName(request.getName().trim());
        conn.setSupplierPunchoutUrl(blankToNull(request.getSupplierPunchoutUrl()));
        conn.setFromIdentity(StringUtils.hasText(request.getFromIdentity())
            ? request.getFromIdentity().trim() : "ProcureProBuyer");
        conn.setToIdentity(StringUtils.hasText(request.getToIdentity())
            ? request.getToIdentity().trim() : "SupplierNetwork");
        if (StringUtils.hasText(request.getSharedSecret())) {
            conn.setSharedSecret(request.getSharedSecret().trim());
        }
        conn.setDeliveryMode(normalizeMode(request.getDeliveryMode()));
        conn.setEnabled(request.isEnabled());
        conn.setUpdatedAt(LocalDateTime.now());

        if ("HTTP".equals(conn.getDeliveryMode()) && !StringUtils.hasText(conn.getSupplierPunchoutUrl())) {
            throw new RuntimeException("supplierPunchoutUrl is required when deliveryMode is HTTP");
        }
        return toResponse(connectionRepository.save(conn));
    }

    @Transactional
    public ErpTestResult testConnection() {
        Long tenantId = requireTenant();
        PunchoutSupplierConnection conn = connectionRepository.findByTenantId(tenantId)
            .orElseThrow(() -> new RuntimeException("Punchout supplier connection not configured"));

        long start = System.currentTimeMillis();
        ErpTestResult result;
        if ("STUB".equalsIgnoreCase(conn.getDeliveryMode()) || !StringUtils.hasText(conn.getSupplierPunchoutUrl())) {
            result = ErpTestResult.builder()
                .ok(true)
                .latencyMs(System.currentTimeMillis() - start)
                .message("Stub mode — PunchOutSetupRequest will open the local simulate page")
                .responseCode(200)
                .build();
        } else {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(conn.getSupplierPunchoutUrl().trim()))
                    .timeout(Duration.ofSeconds(10))
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
                HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
                int code = response.statusCode();
                boolean ok = code < 500;
                result = ErpTestResult.builder()
                    .ok(ok)
                    .latencyMs(System.currentTimeMillis() - start)
                    .message(ok ? "Supplier URL reachable (HTTP " + code + ")" : "Supplier URL returned " + code)
                    .responseCode(code)
                    .build();
            } catch (Exception e) {
                result = ErpTestResult.builder()
                    .ok(false)
                    .latencyMs(System.currentTimeMillis() - start)
                    .message("Could not reach supplier URL: " + e.getMessage())
                    .responseCode(0)
                    .build();
            }
        }
        conn.setLastTestAt(LocalDateTime.now());
        conn.setLastTestStatus(result.isOk() ? "OK" : "FAILED");
        conn.setLastTestMessage(result.getMessage());
        connectionRepository.save(conn);
        return result;
    }

    private PunchoutSupplierConnectionResponse toResponse(PunchoutSupplierConnection c) {
        boolean secretSet = StringUtils.hasText(c.getSharedSecret());
        return PunchoutSupplierConnectionResponse.builder()
            .id(c.getId())
            .name(c.getName())
            .supplierPunchoutUrl(c.getSupplierPunchoutUrl())
            .fromIdentity(c.getFromIdentity())
            .toIdentity(c.getToIdentity())
            .sharedSecretSet(secretSet)
            .sharedSecretMasked(secretSet ? "••••••••" : null)
            .deliveryMode(c.getDeliveryMode())
            .enabled(c.isEnabled())
            .lastTestAt(c.getLastTestAt())
            .lastTestStatus(c.getLastTestStatus())
            .lastTestMessage(c.getLastTestMessage())
            .updatedAt(c.getUpdatedAt())
            .build();
    }

    private String normalizeMode(String mode) {
        if (!StringUtils.hasText(mode)) return "STUB";
        String m = mode.trim().toUpperCase(Locale.ROOT);
        if ("HTTP".equals(m) || "STUB".equals(m)) return m;
        throw new RuntimeException("deliveryMode must be STUB or HTTP");
    }

    private Long requireTenant() {
        return TenantContext.requireCurrentTenant();
    }

    private static String blankToNull(String v) {
        return StringUtils.hasText(v) ? v.trim() : null;
    }
}
