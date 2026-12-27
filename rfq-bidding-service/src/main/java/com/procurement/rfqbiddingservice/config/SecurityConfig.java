package com.procurement.rfqbiddingservice.config;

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

                .requestMatchers(HttpMethod.POST, "/api/rfqs")
                    .hasAnyAuthority("rfq:create", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/rfqs/*/close")
                    .hasAnyAuthority("rfq:close", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/rfqs/*/rounds")
                    .hasAnyAuthority("rfq:update", "rfq:create", "rfq:close", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/rfqs/*/cancel")
                    .hasAnyAuthority("rfq:cancel", SUPER)
                .requestMatchers(HttpMethod.PUT, "/api/rfqs/*")
                    .hasAnyAuthority("rfq:update", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/rfqs/status/*")
                    .hasAnyAuthority("rfq:read", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/rfqs/*/winning-bid")
                    .hasAnyAuthority("rfq:read", "bids:read", "po:create", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/rfqs", "/api/rfqs/*")
                    .hasAnyAuthority("rfq:read", SUPER)

                .requestMatchers(HttpMethod.POST, "/api/bids/*/evaluate")
                    .hasAnyAuthority("bids:evaluate", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/bids/*/award")
                    .hasAnyAuthority("bids:evaluate", "rfq:update", SUPER)
                .requestMatchers(HttpMethod.POST, "/api/bids")
                    .hasAnyAuthority("bids:submit", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/bids/*")
                    .hasAnyAuthority("bids:read", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/bids/rfq/*/ranked")
                    .hasAnyAuthority("bids:read", "bids:evaluate", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/bids/rfq/*/ranked-by-price")
                    .hasAnyAuthority("bids:read", "bids:evaluate", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/bids/rfq/*/current-round")
                    .hasAnyAuthority("bids:read", "rfq:read", "bids:submit", SUPER)
                .requestMatchers(HttpMethod.GET, "/api/bids/**")
                    .hasAnyAuthority("bids:read", SUPER)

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
