package com.nexdrop.security.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Filter inspecting HTTP Authorization header for Bearer JWT access tokens.
 * Verifies HS256 signature and binds the validated NexDropPrincipal to the SecurityContext.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final com.nexdrop.domain.user.repository.UserRepository userRepository;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            com.nexdrop.domain.user.repository.UserRepository userRepository) {
        this.jwtTokenService = jwtTokenService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            try {
                NexDropPrincipal principal = jwtTokenService.validateAndParseToken(token);

                // Invalidate tokens for deactivated accounts, suspended societies, or invalidated tokens immediately
                java.util.Optional<com.nexdrop.domain.user.model.User> userOpt = userRepository.findByIdWithSociety(principal.userId());
                boolean isUserActive = userOpt
                        .map(com.nexdrop.domain.user.model.User::isActive)
                        .orElse(false);

                boolean isSocietyActive = userOpt
                        .map(u -> u.getRole() == com.nexdrop.domain.user.model.UserRole.PLATFORM_SUPER_ADMIN ||
                                (u.getSociety() != null && u.getSociety().isActive() &&
                                 u.getSociety().getStatus() != com.nexdrop.domain.user.model.SocietyStatus.SUSPENDED &&
                                 u.getSociety().getStatus() != com.nexdrop.domain.user.model.SocietyStatus.REJECTED))
                        .orElse(false);

                boolean isTokenValid = isUserActive && isSocietyActive;
                if (isTokenValid && userOpt.isPresent()) {
                    com.nexdrop.domain.user.model.User user = userOpt.get();

                    // 1. Mandatory deterministic invalidation via password fingerprint
                    if (principal.passwordFingerprint() == null || principal.passwordFingerprint().isBlank()
                            || user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
                        isTokenValid = false;
                        log.debug("JWT rejected: missing password fingerprint or credential hash for user {}", principal.userId());
                    } else {
                        String currentFingerprint = jwtTokenService.computeFingerprint(user.getPasswordHash());
                        boolean fingerprintMatches = java.security.MessageDigest.isEqual(
                                principal.passwordFingerprint().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                currentFingerprint.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        if (!fingerprintMatches) {
                            isTokenValid = false;
                            log.debug("JWT rejected: password fingerprint mismatch for user {}", principal.userId());
                        }
                    }

                    // 2. Defense-in-depth: timestamp comparison
                    if (isTokenValid && user.getTokenInvalidatedAt() != null && principal.issuedAt() != null) {
                        long issuedSecond = principal.issuedAt().getEpochSecond();
                        long invalidatedSecond = user.getTokenInvalidatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().getEpochSecond();
                        if (issuedSecond < invalidatedSecond) {
                            isTokenValid = false;
                            log.debug("JWT rejected: token issued at epoch second {} before invalidation epoch second {} for user {}",
                                    issuedSecond, invalidatedSecond, principal.userId());
                        }
                    }
                }

                if (isTokenValid) {
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()))
                    );
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                } else {
                    log.debug("JWT rejected: user {} is deactivated or does not exist", principal.userId());
                }

            } catch (Exception ex) {
                log.debug("JWT authentication failed on path {}: {}", request.getRequestURI(), ex.getMessage());
                // Leave SecurityContext empty; AuthenticationEntryPoint will return HTTP 401 if endpoint is protected
            }
        }

        filterChain.doFilter(request, response);
    }
}

