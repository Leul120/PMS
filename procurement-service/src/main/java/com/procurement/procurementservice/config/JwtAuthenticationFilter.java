package com.procurement.procurementservice.config;

import com.procurement.procurementservice.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String jwt = getJwtFromRequest(request);

            if (StringUtils.hasText(jwt) && tokenProvider.validateToken(jwt)) {
                Long userId = tokenProvider.getUserIdFromToken(jwt);
                String email = tokenProvider.getEmailFromToken(jwt);
                String role = tokenProvider.getRoleFromToken(jwt);

                Long tenantId = tokenProvider.getTenantIdFromToken(jwt);
                if (tenantId == null) {
                    String headerTenant = request.getHeader("X-Tenant-ID");
                    if (StringUtils.hasText(headerTenant)) {
                        try {
                            tenantId = Long.parseLong(headerTenant.trim());
                        } catch (NumberFormatException ex) {
                            log.warn("Invalid X-Tenant-ID header: {}", headerTenant);
                        }
                    }
                }

                java.util.List<org.springframework.security.core.GrantedAuthority> authorities = new java.util.ArrayList<>();
                if (role != null && !role.isBlank()) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
                }
                String permissionsClaim = tokenProvider.getPermissionsFromToken(jwt);
                if (permissionsClaim != null && !permissionsClaim.isBlank()) {
                    for (String p : permissionsClaim.split(",")) {
                        String key = p.trim();
                        if (!key.isEmpty()) {
                            authorities.add(new SimpleGrantedAuthority(key));
                        }
                    }
                }

                UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                        userId,
                        email,
                        authorities
                    );

                SecurityContextHolder.getContext().setAuthentication(authentication);

                if (tenantId != null) {
                    TenantContext.setCurrentTenant(tenantId);
                }

                log.debug("Authenticated user={} role={} tenant={}", email, role, tenantId);
            }
        } catch (Exception ex) {
            log.error("Could not set user authentication in security context", ex);
        }

        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
