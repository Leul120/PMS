package com.procurement.procurementservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final IdempotencyFilter idempotencyFilter;

    private static final String SUPER = "ROLE_SUPER_ADMIN";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/actuator/**").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                .requestMatchers(HttpMethod.GET, "/api/procurement/requisitions", "/api/procurement/requisitions/**")
                    .hasAnyAuthority("requisitions:create", "requisitions:approve", "po:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions/*/approve")
                    .hasAnyAuthority("requisitions:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions/*/submit")
                    .hasAnyAuthority("requisitions:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions/*/cancel")
                    .hasAnyAuthority("requisitions:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions/*/split")
                    .hasAnyAuthority("requisitions:split", "requisitions:create", "rfq:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions/*/allocations/link-rfq")
                    .hasAnyAuthority("requisitions:split", "requisitions:create", "rfq:create", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/requisitions/*")
                    .hasAnyAuthority("requisitions:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/requisitions")
                    .hasAnyAuthority("requisitions:create", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/purchase-orders", "/api/purchase-orders/**")
                    .hasAnyAuthority("po:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders/*/approve", "/api/purchase-orders/*/reject")
                    .hasAnyAuthority("po:approve", "po:reject", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders/*/acknowledge")
                    .hasAnyAuthority("po:acknowledge", "po:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders/*/cancel")
                    .hasAnyAuthority("po:create", "po:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders")
                    .hasAnyAuthority("po:create", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/purchase-orders/*/status")
                    .hasAnyAuthority("po:create", "po:approve", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/purchase-orders/*")
                    .hasAnyAuthority("po:create", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/contracts", "/api/procurement/contracts/**")
                    .hasAnyAuthority("contracts:read", "contracts:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/contracts", "/api/procurement/contracts/*/activate", "/api/procurement/contracts/*/cancel", "/api/procurement/contracts/*/amend")
                    .hasAnyAuthority("contracts:manage", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/contracts/*")
                    .hasAnyAuthority("contracts:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/delegations", "/api/procurement/delegations/**")
                    .hasAnyAuthority("workflows:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/delegations", "/api/procurement/delegations/*/deactivate")
                    .hasAnyAuthority("workflows:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/workflows", "/api/procurement/workflows/**")
                    .hasAnyAuthority("workflows:read", "workflows:manage", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/workflows")
                    .hasAnyAuthority("workflows:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/budgets", "/api/procurement/budgets/**")
                    .hasAnyAuthority("budgets:read", "budgets:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/budgets")
                    .hasAnyAuthority("budgets:manage", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/budgets/*")
                    .hasAnyAuthority("budgets:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/change-orders/**",
                        "/api/procurement/purchase-orders/*/change-orders")
                    .hasAnyAuthority("po:read", "po:change-order", "po:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/purchase-orders/*/change-orders",
                        "/api/procurement/change-orders/*/submit")
                    .hasAnyAuthority("po:change-order", "po:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/change-orders/*/approve",
                        "/api/procurement/change-orders/*/reject")
                    .hasAnyAuthority("po:approve", "po:reject", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/policies", "/api/procurement/policies/**")
                    .hasAnyAuthority("policies:read", "policies:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/policies", "/api/procurement/policies/*/deactivate")
                    .hasAnyAuthority("policies:manage", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/policies/*")
                    .hasAnyAuthority("policies:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/attachments", "/api/procurement/attachments/**")
                    .hasAnyAuthority("po:read", "requisitions:create", "attachments:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/attachments")
                    .hasAnyAuthority("po:create", "requisitions:create", "attachments:manage", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/procurement/attachments/*")
                    .hasAnyAuthority("attachments:manage", "po:create", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/integrations/erp", "/api/procurement/integrations/erp/**")
                    .hasAnyAuthority("integrations:read", "integrations:manage", "settings:read", "settings:update", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/integrations/erp/connection")
                    .hasAnyAuthority("integrations:manage", "settings:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/integrations/erp/connection/test")
                    .hasAnyAuthority("integrations:manage", "settings:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/integrations/erp/exports/**")
                    .hasAnyAuthority("integrations:manage", "po:create", "po:approve", "settings:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/procurement/integrations/punchout", "/api/procurement/integrations/punchout/**")
                    .hasAnyAuthority("integrations:read", "integrations:manage", "settings:read", "settings:update", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/procurement/integrations/punchout/connection")
                    .hasAnyAuthority("integrations:manage", "settings:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/procurement/integrations/punchout/connection/test")
                    .hasAnyAuthority("integrations:manage", "settings:update", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/procurement/punchout/site/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/procurement/punchout/site/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/procurement/punchout/orderMessage").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/procurement/punchout/cxml/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/procurement/punchout/setup")
                    .hasAnyAuthority("requisitions:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/procurement/punchout/sessions/**")
                    .hasAnyAuthority("requisitions:create", "requisitions:approve", SUPER)

                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(idempotencyFilter, JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-User-Id"));
        configuration.setAllowCredentials(false);
        configuration.setExposedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
