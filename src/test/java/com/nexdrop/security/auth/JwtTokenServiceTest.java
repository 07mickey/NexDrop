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
    @DisplayName("Successfully creates service and issues valid tokens with 256-bit secret and full SHA-256 fingerprint")
    void shouldGenerateAndValidateTokenSuccessfully() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);
        String bcryptHash = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

        String token = service.generateToken(101L, 1L, UserRole.RESIDENT, bcryptHash);
        assertThat(token).isNotBlank();

        NexDropPrincipal principal = service.validateAndParseToken(token);
        assertThat(principal.userId()).isEqualTo(101L);
        assertThat(principal.societyId()).isEqualTo(1L);
        assertThat(principal.role()).isEqualTo(UserRole.RESIDENT);
        assertThat(principal.passwordFingerprint()).hasSize(64);
        assertThat(principal.passwordFingerprint()).isEqualTo(service.computeFingerprint(bcryptHash));
    }

    @Test
    @DisplayName("Rejects token generation when passwordHash is null or blank")
    void shouldRejectTokenGenerationWithoutPasswordHash() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);

        assertThatThrownBy(() -> service.generateToken(101L, 1L, UserRole.RESIDENT, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("passwordHash");

        assertThatThrownBy(() -> service.generateToken(101L, 1L, UserRole.RESIDENT, "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("passwordHash");
    }

    @Test
    @DisplayName("Rejects signed token missing required pwd fingerprint claim")
    void shouldRejectTokenMissingFingerprintClaim() throws Exception {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);
        String headerB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long now = java.time.Instant.now().getEpochSecond();
        String payloadJson = "{\"sub\":\"101\",\"societyId\":1,\"role\":\"RESIDENT\",\"iat\":" + now + ",\"exp\":" + (now + 600) + ",\"iss\":\"nexdrop\"}";
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String signingInput = headerB64 + "." + payloadB64;

        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(Base64.getDecoder().decode(VALID_SECRET), "HmacSHA256"));
        String sigB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(signingInput.getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        String unsignedPwdToken = signingInput + "." + sigB64;
        assertThatThrownBy(() -> service.validateAndParseToken(unsignedPwdToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("pwd");
    }

    @Test
    @DisplayName("Rejects token with tampered signature")
    void shouldRejectTamperedToken() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 30, objectMapper);
        String token = service.generateToken(101L, 1L, UserRole.RESIDENT, "$2a$10$hashvaluefortestingonly1234567890");
        String tampered = token.substring(0, token.length() - 4) + "XXXX";

        assertThatThrownBy(() -> service.validateAndParseToken(tampered))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid JWT signature");
    }
}
