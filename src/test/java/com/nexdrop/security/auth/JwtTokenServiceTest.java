package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.NexDropApplication;
import com.nexdrop.domain.user.model.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String VALID_SECRET = "dGhpcy1pcy1hLXNlY3VyZS1zYW1wbGUtand0LXNlY3JldC1rZXktd2l0aC0yNTYtYml0cyE=";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Fail-fast: Spring Context aborts startup when production JWT secret is missing")
    void shouldAbortSpringApplicationStartupWhenJwtSecretIsMissing() {
        SpringApplicationBuilder app = new SpringApplicationBuilder(NexDropApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("test");

        assertThatThrownBy(() -> app.run(
                "--spring.datasource.url=jdbc:h2:mem:jwt_isolated_db;DB_CLOSE_DELAY=-1;MODE=MySQL",
                "--nexdrop.security.jwt-secret="
        ))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("JWT secret key configuration is missing! An environment-provided secret is required (minimum 256 bits).");
    }

    @Test
    @DisplayName("Fail-fast: throws IllegalStateException when JWT secret is null or empty")
    void shouldFailWhenSecretIsNullOrEmpty() {
        assertThatThrownBy(() -> new JwtTokenService(null, 30, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT secret key configuration is missing");

        assertThatThrownBy(() -> new JwtTokenService("", 30, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT secret key configuration is missing");

        assertThatThrownBy(() -> new JwtTokenService("   ", 30, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT secret key configuration is missing");
    }

    @Test
    @DisplayName("Fail-fast: throws IllegalStateException when JWT secret is shorter than 256 bits (32 bytes)")
    void shouldFailWhenSecretIsTooShort() {
        // 16 bytes base64 encoded
        String shortSecret = Base64.getEncoder().encodeToString("short-secret-16b".getBytes());

        assertThatThrownBy(() -> new JwtTokenService(shortSecret, 30, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 256 bits");

        // Raw string shorter than 32 bytes
        assertThatThrownBy(() -> new JwtTokenService("short_raw_string", 30, objectMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 256 bits");
    }

    @Test
    @DisplayName("Successfully creates service and issues valid tokens with 256-bit secret")
    void shouldGenerateAndValidateTokenSuccessfully() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);

        String token = service.generateToken(101L, 1L, UserRole.RESIDENT);
        assertThat(token).isNotBlank();

        NexDropPrincipal principal = service.validateAndParseToken(token);
        assertThat(principal.userId()).isEqualTo(101L);
        assertThat(principal.societyId()).isEqualTo(1L);
        assertThat(principal.role()).isEqualTo(UserRole.RESIDENT);
    }

    @Test
    @DisplayName("Rejects token with tampered signature")
    void shouldRejectTamperedToken() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);
        String token = service.generateToken(101L, 1L, UserRole.RESIDENT);
        String tampered = token.substring(0, token.length() - 4) + "XXXX";

        assertThatThrownBy(() -> service.validateAndParseToken(tampered))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid JWT signature");
    }
}
