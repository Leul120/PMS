package com.procurement.deliveryinvoiceservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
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
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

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

                .requestMatchers(HttpMethod.GET, "/api/deliveries/**")
                    .hasAnyAuthority("deliveries:read", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/deliveries/*/status")
                    .hasAnyAuthority("deliveries:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/deliveries")
                    .hasAnyAuthority("deliveries:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/deliveries/*/returns")
                    .hasAnyAuthority("deliveries:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/deliveries/*/documents")
                    .hasAnyAuthority("deliveries:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/deliveries/*/documents/**")
                    .hasAnyAuthority("deliveries:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/returns/*/transition")
                    .hasAnyAuthority("deliveries:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/deliveries/*/returns", "/api/returns/*/complete")
                    .hasAnyAuthority("deliveries:update", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/invoices/**")
                    .hasAnyAuthority("invoices:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/e-invoices/parse")
                    .hasAnyAuthority("invoices:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/documents")
                    .hasAnyAuthority("invoices:create", "invoices:approve", "invoices:dispute", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/invoices/{invoiceId}/payment-hold")
                    .hasAnyAuthority("invoices:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/validate")
                    .hasAnyAuthority("three-way-match:validate", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/mark-paid")
                    .hasAuthority(SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/payments")
                    .hasAnyAuthority("invoices:mark-paid", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/adjustments")
                    .hasAnyAuthority("invoices:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/adjustments/*/approve",
                    "/api/invoices/{invoiceId}/adjustments/*/reject")
                    .hasAnyAuthority("invoices:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/corrections")
                    .hasAnyAuthority("invoices:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/invoices/{invoiceId}/corrections")
                    .hasAnyAuthority("invoices:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/payment-hold")
                    .hasAnyAuthority("invoices:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/assign-approval",
                    "/api/invoices/{invoiceId}/approve", "/api/invoices/{invoiceId}/reject")
                    .hasAnyAuthority("invoices:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices/{invoiceId}/dispute")
                    .hasAnyAuthority("invoices:dispute", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/invoices")
                    .hasAnyAuthority("invoices:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/invoice-controls/**")
                    .hasAnyAuthority("invoices:approve", "settings:read", "settings:update", SUPER)
                .requestMatchers("/api/invoice-controls/**")
                    .hasAnyAuthority("settings:update", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/payment-batches/**")
                    .hasAnyAuthority("payments:manage", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/payment-batches/**")
                    .hasAnyAuthority("payments:manage", SUPER)

                .requestMatchers(HttpMethod.POST, "/api/threewaymatch/validate")
                    .hasAnyAuthority("three-way-match:validate", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/threewaymatch/**")
                    .hasAnyAuthority("three-way-match:validate", "invoices:read", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/settings/match-tolerance")
                    .hasAnyAuthority("settings:read", "three-way-match:validate", "settings:update", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/settings/match-tolerance")
                    .hasAnyAuthority("settings:update", SUPER)

                .requestMatchers(HttpMethod.POST, "/api/disputes/{disputeId}/resolve")
                    .hasAnyAuthority("disputes:resolve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/disputes")
                    .hasAnyAuthority("invoices:dispute", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/disputes/**")
                    .hasAnyAuthority("invoices:read", "disputes:resolve", SUPER)

                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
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
