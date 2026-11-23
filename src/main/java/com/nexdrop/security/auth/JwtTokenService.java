package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.user.model.UserRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * Service managing RFC 7519 JSON Web Signature (JWS) generation and verification using HS256.
 * Implements minimal JWT claims (sub, societyId, role, iat, exp, iss) and constant-time signature verification.
 */
@Service
public class JwtTokenService {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String ISSUER = "nexdrop";
    private static final String HEADER_JSON_BASE64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final byte[] secretKeyBytes;
    private final long expirationSeconds;
    private final ObjectMapper objectMapper;

    public JwtTokenService(
            @Value("${nexdrop.security.jwt-secret:}") String jwtSecretConfig,
            @Value("${nexdrop.security.jwt-expiration-minutes:30}") long expirationMinutes,
            @org.springframework.beans.factory.annotation.Autowired(required = false) ObjectMapper objectMapper) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.expirationSeconds = expirationMinutes * 60;
        this.secretKeyBytes = resolveAndValidateSecretKey(jwtSecretConfig);
    }

    /**
     * Generates a signed JWT access token containing minimal security claims.
     *
     * @param userId caller user ID (subject)
     * @param societyId tenant society ID
     * @param role user role
     * @return signed JWT string
     */
    public String generateToken(Long userId, Long societyId, UserRole role) {
        if (userId == null || societyId == null || role == null) {
            throw new IllegalArgumentException("userId, societyId, and role must not be null");
        }

        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(expirationSeconds);

        Map<String, Object> claims = Map.of(
                "sub", String.valueOf(userId),
                "societyId", societyId,
                "role", role.name(),
                "iat", now.getEpochSecond(),
                "exp", expiry.getEpochSecond(),
                "iss", ISSUER
        );

        try {
            String payloadJson = objectMapper.writeValueAsString(claims);
            String payloadBase64 = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));

            String signingInput = HEADER_JSON_BASE64 + "." + payloadBase64;
            String signatureBase64 = computeHmacSha256(signingInput);

            return signingInput + "." + signatureBase64;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate JWT access token", e);
        }
    }

    /**
     * Validates signature, expiration, and issuer of a JWT token, returning the authenticated NexDropPrincipal.
     *
     * @param token raw JWT token string
     * @return validated NexDropPrincipal
     * @throws BadCredentialsException if token signature, format, or expiration is invalid
     */
    public NexDropPrincipal validateAndParseToken(String token) {
        if (token == null || token.isBlank()) {
            throw new BadCredentialsException("JWT token is missing or empty");
        }

        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            throw new BadCredentialsException("Malformed JWT token structure");
        }

        String headerBase64 = parts[0];
        String payloadBase64 = parts[1];
        String signatureBase64 = parts[2];

        // 1. Verify cryptographic HMAC signature in constant time
        String signingInput = headerBase64 + "." + payloadBase64;
        String expectedSignature = computeHmacSha256(signingInput);

        byte[] expectedBytes = expectedSignature.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = signatureBase64.getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new BadCredentialsException("Invalid JWT signature");
        }

        // 2. Decode and parse claims payload
        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(payloadBase64);
            JsonNode payload = objectMapper.readTree(payloadBytes);

            // 3. Verify issuer
            JsonNode issNode = payload.get("iss");
            if (issNode == null || !ISSUER.equals(issNode.asText())) {
                throw new BadCredentialsException("Invalid token issuer: expected " + ISSUER);
            }

            // 4. Verify expiration
            JsonNode expNode = payload.get("exp");
            if (expNode == null) {
                throw new BadCredentialsException("Token missing exp claim");
            }
            long expEpochSecond = expNode.asLong();
            if (Instant.now().getEpochSecond() > expEpochSecond) {
                throw new BadCredentialsException("JWT access token has expired");
            }

            // 5. Extract principal claims
            JsonNode subNode = payload.get("sub");
            JsonNode societyIdNode = payload.get("societyId");
            JsonNode roleNode = payload.get("role");

            if (subNode == null || societyIdNode == null || roleNode == null) {
                throw new BadCredentialsException("Token missing required principal claims (sub, societyId, role)");
            }

            Long userId = Long.valueOf(subNode.asText());
            Long societyId = societyIdNode.asLong();
            UserRole role = UserRole.valueOf(roleNode.asText());

            return new NexDropPrincipal(userId, societyId, role, null);
        } catch (BadCredentialsException e) {
            throw e;
        } catch (Exception e) {
            throw new BadCredentialsException("Failed to parse JWT claims", e);
        }
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    private String computeHmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretKeyBytes, HMAC_SHA256));
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(rawHmac);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", e);
        }
    }

    private byte[] resolveAndValidateSecretKey(String configSecret) {
        if (configSecret == null || configSecret.trim().isEmpty()) {
            throw new IllegalStateException(
                    "JWT secret key configuration is missing! An environment-provided secret is required (minimum 256 bits).");
        }

        String secret = configSecret.trim();
        byte[] keyBytes;

        if (secret.startsWith("base64:")) {
            keyBytes = Base64.getDecoder().decode(secret.substring(7));
        } else if (secret.startsWith("hex:")) {
            keyBytes = HexFormat.of().parseHex(secret.substring(4));
        } else {
            // Check if secret is valid base64 (32 bytes = 44 base64 chars)
            try {
                byte[] decoded = Base64.getDecoder().decode(secret);
                if (decoded.length >= 32) {
                    keyBytes = decoded;
                } else {
                    keyBytes = secret.getBytes(StandardCharsets.UTF_8);
                }
            } catch (IllegalArgumentException ex) {
                keyBytes = secret.getBytes(StandardCharsets.UTF_8);
            }
        }

        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret key must be at least 256 bits (32 bytes) for HS256. Provided key length: "
                            + (keyBytes.length * 8) + " bits.");
        }

        return keyBytes;
    }
}
