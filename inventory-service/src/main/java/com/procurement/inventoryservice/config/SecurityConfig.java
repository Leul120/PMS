package com.procurement.inventoryservice.config;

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
                .requestMatchers(HttpMethod.GET, "/api/inventory/**")
                    .hasAnyAuthority("inventory:read", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/inventory/config")
                    .hasAnyAuthority("inventory:update", "settings:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/inventory/attributes", "/api/inventory/reason-codes")
                    .hasAnyAuthority("inventory:update", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/inventory/attributes/**", "/api/inventory/reason-codes/**")
                    .hasAnyAuthority("inventory:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/inventory/adjustments/**")
                    .hasAnyAuthority("inventory:approve", "inventory:adjust", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/inventory/adjustments/pending/*/resolve")
                    .hasAnyAuthority("inventory:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/inventory/*/adjust")
                    .hasAnyAuthority("inventory:adjust", "inventory:approve", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/inventory/**")
                    .hasAnyAuthority("inventory:update", "inventory:adjust", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/inventory/**")
                    .hasAnyAuthority("inventory:update", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/inventory/**")
                    .hasAnyAuthority("inventory:update", SUPER)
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
