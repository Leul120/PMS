package com.procurement.procurementservice.config;

import com.procurement.procurementservice.entity.IdempotencyRecord;
import com.procurement.procurementservice.service.IdempotencyService;
import com.procurement.procurementservice.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Replays stored responses for POST create endpoints when Idempotency-Key is present.
 * Must run after JWT/tenant context is established (see SecurityConfig filter order).
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 20)
@RequiredArgsConstructor
@Slf4j
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";

    private final IdempotencyService idempotencyService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String key = request.getHeader(HEADER);
        if (!StringUtils.hasText(key)) return true;
        return !IdempotencyService.isIdempotentCreateRoute(request.getMethod(), request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String key = request.getHeader(HEADER).trim();
        if (key.length() > 128) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Idempotency-Key must be at most 128 characters\"}");
            return;
        }

        String routeHash = IdempotencyService.routeHash(request.getMethod(), request.getRequestURI());
        if (TenantContext.getCurrentTenant() != null) {
            Optional<IdempotencyRecord> existing = idempotencyService.find(key, routeHash);
            if (existing.isPresent()) {
                IdempotencyRecord hit = existing.get();
                log.info("Idempotency replay {} {}", routeHash, key);
                response.setStatus(hit.getStatusCode() != null ? hit.getStatusCode() : 200);
                response.setContentType(hit.getContentType() != null
                    ? hit.getContentType() : MediaType.APPLICATION_JSON_VALUE);
                response.setHeader("Idempotency-Replayed", "true");
                response.getOutputStream().write(
                    hit.getResponseBody() != null
                        ? hit.getResponseBody().getBytes(StandardCharsets.UTF_8)
                        : new byte[0]);
                return;
            }
        }

        ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(request, wrapped);
            if (TenantContext.getCurrentTenant() != null
                    && wrapped.getStatus() >= 200 && wrapped.getStatus() < 300) {
                byte[] body = wrapped.getContentAsByteArray();
                String text = new String(body, StandardCharsets.UTF_8);
                String ct = wrapped.getContentType();
                idempotencyService.save(key, routeHash, wrapped.getStatus(), text, ct);
            }
        } finally {
            wrapped.copyBodyToResponse();
        }
    }
}
