package com.procurement.vendorservice.config;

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
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/vendors/register")
                    .hasAnyAuthority("vendors:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/status/**")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/categories/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/vendors/categories").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/vendors/categories")
                    .hasAnyAuthority("vendors:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/documents/expiring")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/vendors/documents/**")
                    .hasAnyAuthority("vendors:update", "vendors:delete", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/documents/*/file")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/vendors/*/documents")
                    .hasAnyAuthority("vendors:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/*/documents")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/vendors/*/verify")
                    .hasAnyAuthority("vendors:verify", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/vendors/*/status")
                    .hasAnyAuthority("vendors:update", "vendors:verify", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/vendors/user/**")
                    .hasAnyAuthority("vendors:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/vendors/batch").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/vendors/by-tenant/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/vendors/*").permitAll()
                .requestMatchers(HttpMethod.PUT, "/api/vendors/*")
                    .hasAnyAuthority("vendors:update", SUPER)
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
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(false);
        configuration.setExposedHeaders(List.of("Authorization", "Content-Type"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
