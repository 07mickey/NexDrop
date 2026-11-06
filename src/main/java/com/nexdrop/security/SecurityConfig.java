package com.nexdrop.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Provisional API Security Baseline (Phase 1).
 *
 * <p>NOTE: Authentication and role-based authorization are NOT yet implemented in Phase 1.
 * This configuration establishes the provisional transport security rules:
 * <ul>
 *   <li>Stateless session creation policy (prepared for future token/session architecture decision in Phase 3).</li>
 *   <li>CSRF disabled for stateless REST endpoints.</li>
 *   <li>Public whitelisting restricted strictly to service health telemetry (/api/v1/health) and OpenAPI documentation (/swagger-ui/**, /v3/api-docs/**).</li>
 *   <li>HTTP 401 Unauthorized returned by AuthenticationEntryPoint for unauthenticated requests attempting to access protected endpoints.</li>
 *   <li>All other domain routes require authentication by default.</li>
 * </ul>
 *
 * Full user authentication (evaluating Bearer JWT vs HttpOnly Secure Sessions), RBAC, and society-level
 * tenant isolation will be implemented in Phase 3.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("""
                        {"status":401,"error":"Unauthorized","message":"Authentication required to access this resource","path":"%s"}
                        """.formatted(request.getRequestURI()).trim());
                })
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/health", "/api/v1/health/**").permitAll()
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .anyRequest().authenticated()
            );

        return http.build();
    }
}
