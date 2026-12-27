package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.ErpConnectionRequest;
import com.procurement.procurementservice.dto.ErpConnectionResponse;
import com.procurement.procurementservice.dto.ErpTestResult;
import com.procurement.procurementservice.entity.ErpConnection;
import com.procurement.procurementservice.repository.ErpConnectionRepository;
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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ErpConnectionService {

    private final ErpConnectionRepository connectionRepository;
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    @Transactional(readOnly = true)
    public Optional<ErpConnectionResponse> getConnection() {
        Long tenantId = requireTenant();
        return connectionRepository.findByTenantId(tenantId).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<ErpConnection> findEntity() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) return Optional.empty();
        return connectionRepository.findByTenantId(tenantId);
    }

    @Transactional(readOnly = true)
    public Optional<ErpConnection> findEntityForTenant(Long tenantId) {
        if (tenantId == null) return Optional.empty();
        return connectionRepository.findByTenantId(tenantId);
    }

    @Transactional
    public ErpConnectionResponse upsert(ErpConnectionRequest request) {
        Long tenantId = requireTenant();
        ErpConnection conn = connectionRepository.findByTenantId(tenantId).orElseGet(ErpConnection::new);
        if (conn.getId() == null) {
            conn.setTenantId(tenantId);
            conn.setCreatedAt(LocalDateTime.now());
        }
        conn.setName(request.getName().trim());
        conn.setBaseUrl(blankToNull(request.getBaseUrl()));
        conn.setAuthType(normalizeAuth(request.getAuthType()));
        if (StringUtils.hasText(request.getApiKey())) {
            conn.setApiKey(request.getApiKey().trim());
        }
        conn.setUsername(blankToNull(request.getUsername()));
        conn.setFormat(normalizeFormat(request.getFormat()));
        conn.setDeliveryMode(normalizeMode(request.getDeliveryMode()));
        conn.setEnabled(request.isEnabled());
        conn.setAutoExportOnApprove(request.isAutoExportOnApprove());
        conn.setUpdatedAt(LocalDateTime.now());

        if ("HTTP".equals(conn.getDeliveryMode()) && !StringUtils.hasText(conn.getBaseUrl())) {
            throw new RuntimeException("baseUrl is required when deliveryMode is HTTP");
        }
        return toResponse(connectionRepository.save(conn));
    }

    @Transactional
    public ErpTestResult testConnection() {
        Long tenantId = requireTenant();
        ErpConnection conn = connectionRepository.findByTenantId(tenantId)
            .orElseThrow(() -> new RuntimeException("ERP connection not configured"));

        long start = System.currentTimeMillis();
        ErpTestResult result;
        if ("STUB".equalsIgnoreCase(conn.getDeliveryMode()) || !StringUtils.hasText(conn.getBaseUrl())) {
            result = ErpTestResult.builder()
                .ok(true)
                .latencyMs(System.currentTimeMillis() - start)
                .message("Stub mode — connection accepted without HTTP call")
                .responseCode(200)
                .build();
        } else {
            try {
                HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(conn.getBaseUrl().trim()))
                    .timeout(Duration.ofSeconds(15))
                    .method("HEAD", HttpRequest.BodyPublishers.noBody());
                applyAuth(builder, conn);
                HttpResponse<Void> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.discarding());
                int code = response.statusCode();
                boolean ok = code >= 200 && code < 500; // 401/404 still proves reachability
                result = ErpTestResult.builder()
                    .ok(ok)
                    .latencyMs(System.currentTimeMillis() - start)
                    .message(ok ? "Reached ERP endpoint" : "Unexpected HTTP " + code)
                    .responseCode(code)
                    .build();
            } catch (Exception e) {
                // Fallback GET if HEAD not allowed
                try {
                    HttpRequest.Builder builder = HttpRequest.newBuilder()
                        .uri(URI.create(conn.getBaseUrl().trim()))
                        .timeout(Duration.ofSeconds(15))
                        .GET();
                    applyAuth(builder, conn);
                    HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
                    int code = response.statusCode();
                    boolean ok = code < 500;
                    result = ErpTestResult.builder()
                        .ok(ok)
                        .latencyMs(System.currentTimeMillis() - start)
                        .message(ok ? "Reached ERP endpoint (GET)" : "HTTP " + code)
                        .responseCode(code)
                        .build();
                } catch (Exception e2) {
                    result = ErpTestResult.builder()
                        .ok(false)
                        .latencyMs(System.currentTimeMillis() - start)
                        .message(e2.getMessage() != null ? e2.getMessage() : "Connection failed")
                        .build();
                }
            }
        }

        conn.setLastTestAt(LocalDateTime.now());
        conn.setLastTestStatus(result.isOk() ? "OK" : "FAILED");
        conn.setLastTestMessage(truncate(result.getMessage(), 500));
        conn.setUpdatedAt(LocalDateTime.now());
        connectionRepository.save(conn);
        return result;
    }

    public void applyAuth(HttpRequest.Builder builder, ErpConnection conn) {
        String auth = conn.getAuthType() != null ? conn.getAuthType().toUpperCase(Locale.ROOT) : "NONE";
        if ("API_KEY".equals(auth) && StringUtils.hasText(conn.getApiKey())) {
            builder.header("Authorization", "Bearer " + conn.getApiKey());
            builder.header("X-Api-Key", conn.getApiKey());
        } else if ("BASIC".equals(auth) && StringUtils.hasText(conn.getUsername())) {
            String raw = conn.getUsername() + ":" + (conn.getApiKey() != null ? conn.getApiKey() : "");
            String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
            builder.header("Authorization", "Basic " + encoded);
        }
    }

    private ErpConnectionResponse toResponse(ErpConnection c) {
        return ErpConnectionResponse.builder()
            .id(c.getId())
            .name(c.getName())
            .baseUrl(c.getBaseUrl())
            .authType(c.getAuthType())
            .apiKeyConfigured(StringUtils.hasText(c.getApiKey()))
            .username(c.getUsername())
            .format(c.getFormat())
            .deliveryMode(c.getDeliveryMode())
            .enabled(c.isEnabled())
            .autoExportOnApprove(c.isAutoExportOnApprove())
            .lastTestAt(c.getLastTestAt())
            .lastTestStatus(c.getLastTestStatus())
            .lastTestMessage(c.getLastTestMessage())
            .updatedAt(c.getUpdatedAt())
            .build();
    }

    private Long requireTenant() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required");
        }
        return tenantId;
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private static String normalizeAuth(String auth) {
        if (!StringUtils.hasText(auth)) return "NONE";
        String a = auth.trim().toUpperCase(Locale.ROOT);
        if (!a.equals("NONE") && !a.equals("API_KEY") && !a.equals("BASIC")) {
            throw new RuntimeException("authType must be NONE, API_KEY, or BASIC");
        }
        return a;
    }

    private static String normalizeFormat(String format) {
        if (!StringUtils.hasText(format)) return "JSON";
        String f = format.trim().toUpperCase(Locale.ROOT);
        if (!f.equals("JSON") && !f.equals("CSV")) {
            throw new RuntimeException("format must be JSON or CSV");
        }
        return f;
    }

    private static String normalizeMode(String mode) {
        if (!StringUtils.hasText(mode)) return "STUB";
        String m = mode.trim().toUpperCase(Locale.ROOT);
        if (!m.equals("STUB") && !m.equals("HTTP")) {
            throw new RuntimeException("deliveryMode must be STUB or HTTP");
        }
        return m;
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
