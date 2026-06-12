package com.procurement.authservice.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    /** Platform super-admin may bypass where noted; otherwise permission keys only. */
    private static final String SUPER = "ROLE_SUPER_ADMIN";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/auth/login", "/api/auth/register",
                                 "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()

                .requestMatchers("/api/super-admin/**").hasAuthority(SUPER)

                .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()

                .requestMatchers(HttpMethod.GET, "/api/auth/users")
                    .hasAnyAuthority("users:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/auth/invite")
                    .hasAnyAuthority("users:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/auth/users/{userId}")
                    .hasAnyAuthority("users:read", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/auth/users/{userId}")
                    .hasAnyAuthority("users:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/auth/users/*/unlock")
                    .hasAnyAuthority("users:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/auth/audit-logs")
                    .hasAnyAuthority("audit:read", SUPER)
                .requestMatchers("/api/auth/admin/users/**").hasAnyAuthority("users:update", SUPER)
                .requestMatchers("/api/admin/users/**").hasAnyAuthority("users:update", SUPER)
                .requestMatchers("/api/tenants/**").hasAuthority(SUPER)

                .requestMatchers(HttpMethod.GET, "/api/auth/rbac/catalog", "/api/auth/rbac/me/permissions")
                    .authenticated()
                .requestMatchers(HttpMethod.GET, "/api/auth/rbac/tenant/roles")
                    .hasAnyAuthority("workflows:manage", "settings:update", "users:create", "users:read", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/auth/rbac/tenant/roles", "/api/auth/rbac/tenant/roles/**")
                    .hasAnyAuthority("workflows:manage", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/auth/rbac/tenant/roles/**")
                    .hasAnyAuthority("workflows:manage", SUPER)
                .requestMatchers(HttpMethod.DELETE, "/api/auth/rbac/tenant/roles/**", "/api/auth/rbac/roles/**")
                    .hasAnyAuthority("workflows:manage", SUPER)

                .requestMatchers(HttpMethod.GET, "/api/auth/settings/**").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/auth/settings")
                    .hasAnyAuthority("settings:update", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/auth/settings/security")
                    .hasAnyAuthority("settings:update", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/auth/settings/notifications").authenticated()

                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        String frontendUrl = System.getenv().getOrDefault("FRONTEND_URL", "http://localhost:3000");
        configuration.setAllowedOriginPatterns(List.of(
            "http://localhost:3000", "http://localhost:*", "http://127.0.0.1:3000",
            "http://frontend:3000", frontendUrl
        ));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Tenant-ID", "X-User-Id"));
        configuration.setAllowCredentials(true);
        configuration.setExposedHeaders(List.of("Authorization", "Content-Type"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
