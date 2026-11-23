package com.nexdrop.security.crypto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmCryptoServiceTest {

    private SecretKey validTestKey;
    private AesGcmCryptoService cryptoService;

    @BeforeEach
    void setUp() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256, new SecureRandom());
        validTestKey = keyGen.generateKey();
        cryptoService = new AesGcmCryptoService(validTestKey);
    }

    @Test
    @DisplayName("Should successfully encrypt valid OTP")
    void shouldEncryptValidOtp() {
        String plainOtp = "482910";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        assertThat(encrypted).isNotNull();
        assertThat(encrypted.encryptedOtp()).isNotBlank();
        assertThat(encrypted.initializationVector()).isNotBlank();
        assertThat(encrypted.authTag()).isNotBlank();
        assertThat(encrypted.keyVersion()).isEqualTo(1);

        // Verify Base64 formats and expected lengths
        byte[] ivBytes = Base64.getDecoder().decode(encrypted.initializationVector());
        assertThat(ivBytes).hasSize(12);

        byte[] tagBytes = Base64.getDecoder().decode(encrypted.authTag());
        assertThat(tagBytes).hasSize(16);
    }

    @Test
    @DisplayName("Should decrypt encrypted data and return original plaintext OTP")
    void shouldDecryptToOriginalOtp() {
        String plainOtp = "729104";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        String decrypted = cryptoService.decrypt(encrypted);
        assertThat(decrypted).isEqualTo(plainOtp);
    }

    @Test
    @DisplayName("Should produce different nonces (IVs) when encrypting same OTP twice")
    void shouldProduceDifferentNoncesForSameOtp() {
        String plainOtp = "123456";
        EncryptedOtpData enc1 = cryptoService.encrypt(plainOtp);
        EncryptedOtpData enc2 = cryptoService.encrypt(plainOtp);

        assertThat(enc1.initializationVector()).isNotEqualTo(enc2.initializationVector());
        assertThat(enc1.encryptedOtp()).isNotEqualTo(enc2.encryptedOtp());

        // Both decrypt back to the same OTP
        assertThat(cryptoService.decrypt(enc1)).isEqualTo(plainOtp);
        assertThat(cryptoService.decrypt(enc2)).isEqualTo(plainOtp);
    }

    @Test
    @DisplayName("Should reject tampered ciphertext with authentication failure")
    void shouldRejectTamperedCiphertext() {
        String plainOtp = "998877";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        // Tamper with ciphertext by flipping a bit in Base64
        byte[] cipherBytes = Base64.getDecoder().decode(encrypted.encryptedOtp());
        cipherBytes[0] ^= 0x01; // flip 1 bit
        String tamperedCipher = Base64.getEncoder().encodeToString(cipherBytes);

        EncryptedOtpData tamperedData = new EncryptedOtpData(
                tamperedCipher,
                encrypted.initializationVector(),
                encrypted.authTag(),
                encrypted.keyVersion()
        );

        assertThatThrownBy(() -> cryptoService.decrypt(tamperedData))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("data integrity verification failed");
    }

    @Test
    @DisplayName("Should reject tampered authentication tag")
    void shouldRejectTamperedAuthTag() {
        String plainOtp = "554433";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        byte[] tagBytes = Base64.getDecoder().decode(encrypted.authTag());
        tagBytes[0] ^= 0x01;
        String tamperedTag = Base64.getEncoder().encodeToString(tagBytes);

        EncryptedOtpData tamperedData = new EncryptedOtpData(
                encrypted.encryptedOtp(),
                encrypted.initializationVector(),
                tamperedTag,
                encrypted.keyVersion()
        );

        assertThatThrownBy(() -> cryptoService.decrypt(tamperedData))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("data integrity verification failed");
    }

    @Test
    @DisplayName("Should fail decryption when using incorrect key")
    void shouldFailDecryptionWithIncorrectKey() throws NoSuchAlgorithmException {
        String plainOtp = "654321";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256, new SecureRandom());
        SecretKey anotherKey = keyGen.generateKey();
        AesGcmCryptoService wrongKeyService = new AesGcmCryptoService(anotherKey);

        assertThatThrownBy(() -> wrongKeyService.decrypt(encrypted))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("data integrity verification failed");
    }

    @Test
    @DisplayName("Should reject invalid key length")
    void shouldRejectInvalidKeyLength() {
        byte[] shortKey = new byte[16]; // 128-bit key, requires 256-bit (32 bytes)
        new SecureRandom().nextBytes(shortKey);

        assertThatThrownBy(() -> new AesGcmCryptoService(shortKey))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be exactly 32 bytes");

        byte[] longKey = new byte[48];
        new SecureRandom().nextBytes(longKey);

        assertThatThrownBy(() -> new AesGcmCryptoService(longKey))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be exactly 32 bytes");
    }

    @Test
    @DisplayName("Should reject missing or blank key configuration without silently defaulting")
    void shouldRejectMissingKeyConfiguration() {
        assertThatThrownBy(() -> new AesGcmCryptoService(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");

        assertThatThrownBy(() -> new AesGcmCryptoService("   "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");

        assertThatThrownBy(() -> new AesGcmCryptoService((String) null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    @DisplayName("Should successfully initialize with valid hex: key and perform round-trip encryption/decryption")
    void shouldInitializeWithValidHexKey() {
        String hexKey = "hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        AesGcmCryptoService service = new AesGcmCryptoService(hexKey);

        String plainOtp = "847291";
        EncryptedOtpData encrypted = service.encrypt(plainOtp);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo(plainOtp);
    }

    @Test
    @DisplayName("Should successfully initialize with valid base64: key and perform round-trip encryption/decryption")
    void shouldInitializeWithValidBase64Key() {
        byte[] keyBytes = new byte[32];
        new SecureRandom().nextBytes(keyBytes);
        String base64Key = "base64:" + Base64.getEncoder().encodeToString(keyBytes);

        AesGcmCryptoService service = new AesGcmCryptoService(base64Key);

        String plainOtp = "391048";
        EncryptedOtpData encrypted = service.encrypt(plainOtp);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo(plainOtp);
    }

    @Test
    @DisplayName("Should reject invalid hex key with non-hex characters or incorrect length")
    void shouldRejectInvalidHexKey() {
        // Non-hex character ('z')
        String nonHex = "hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789zzzzzz";
        assertThatThrownBy(() -> new AesGcmCryptoService(nonHex))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain exactly 64 hexadecimal characters");

        // Short hex (32 chars instead of 64)
        String shortHex = "hex:0123456789abcdef0123456789abcdef";
        assertThatThrownBy(() -> new AesGcmCryptoService(shortHex))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain exactly 64 hexadecimal characters");

        // Long hex (66 chars)
        String longHex = "hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef00";
        assertThatThrownBy(() -> new AesGcmCryptoService(longHex))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain exactly 64 hexadecimal characters");
    }

    @Test
    @DisplayName("Should reject invalid base64 key with malformed encoding or incorrect decoded length")
    void shouldRejectInvalidBase64Key() {
        // Malformed Base64 characters
        String malformedBase64 = "base64:not-valid-base64!@#$%^&*()";
        assertThatThrownBy(() -> new AesGcmCryptoService(malformedBase64))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not valid Base64");

        // Base64 that decodes to 16 bytes (128-bit key instead of 256-bit)
        String shortBase64 = "base64:" + Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new AesGcmCryptoService(shortBase64))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must decode to exactly 32 bytes");

        // Base64 that decodes to 48 bytes
        String longBase64 = "base64:" + Base64.getEncoder().encodeToString(new byte[48]);
        assertThatThrownBy(() -> new AesGcmCryptoService(longBase64))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must decode to exactly 32 bytes");
    }

    @Test
    @DisplayName("Should reject arbitrary unprefixed raw strings including the old fallback key")
    void shouldRejectUnprefixedRawStrings() {
        // Arbitrary raw passphrase
        assertThatThrownBy(() -> new AesGcmCryptoService("my-super-secret-password-phrase"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be explicitly prefixed with 'hex:' or 'base64:'");

        // 32-character raw string
        assertThatThrownBy(() -> new AesGcmCryptoService("12345678901234567890123456789012"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be explicitly prefixed with 'hex:' or 'base64:'");

        // The exact old fallback key without prefix
        assertThatThrownBy(() -> new AesGcmCryptoService("0123456789abcdef0123456789abcdef"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be explicitly prefixed with 'hex:' or 'base64:'");
    }

    @Test
    @DisplayName("Should ensure no plaintext OTP or encryption key appears in diagnostic output or toString()")
    void shouldNotExposeSensitiveDataInToStringOrExceptions() {
        String plainOtp = "SECRET-OTP-1234";
        EncryptedOtpData encrypted = cryptoService.encrypt(plainOtp);

        String dataString = encrypted.toString();
        assertThat(dataString).doesNotContain(plainOtp);
        assertThat(dataString).contains("***");

        // Verify exception message doesn't reveal plaintext or secret
        assertThatThrownBy(() -> cryptoService.encrypt(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(plainOtp);
    }
}

