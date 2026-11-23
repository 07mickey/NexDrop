package com.nexdrop.security.crypto;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Production-grade AES-256-GCM encryption and decryption service for resident-delegated courier OTPs.
 *
 * <p>Why AES-GCM:
 * <ul>
 *   <li>Galois/Counter Mode (GCM) provides both confidentiality (encryption) and authenticity (integrity).</li>
 *   <li>Detects any unauthorized modification or tampering via a 128-bit authentication tag.</li>
 *   <li>A unique 12-byte (96-bit) nonce/IV generated per operation via {@link SecureRandom} guarantees semantic security.</li>
 * </ul>
 */
@Service
public class AesGcmCryptoService {

    public static final String AES_ALGORITHM = "AES";
    public static final String TRANSFORMATION = "AES/GCM/NoPadding";
    public static final int IV_LENGTH_BYTES = 12;
    public static final int TAG_LENGTH_BITS = 128;
    public static final int TAG_LENGTH_BYTES = 16;
    public static final int KEY_LENGTH_BYTES = 32; // 256 bits

    private final SecretKey secretKey;
    private final int currentKeyVersion;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public AesGcmCryptoService(@Value("${nexdrop.security.otp-master-key:}") String configuredKey) {
        if (configuredKey == null || configuredKey.trim().isEmpty()) {
            throw new IllegalStateException("Courier OTP master encryption key is not configured. NEXDROP_SECURITY_OTP_KEY must be provided.");
        }
        byte[] decodedKey = decodeKey(configuredKey.trim());
        if (decodedKey.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException("Courier OTP master encryption key must be exactly 32 bytes (256 bits), found: " + decodedKey.length + " bytes");
        }
        this.secretKey = new SecretKeySpec(decodedKey, AES_ALGORITHM);
        this.currentKeyVersion = 1;
    }

    public AesGcmCryptoService(byte[] keyBytes) {
        this(keyBytes, 1);
    }

    public AesGcmCryptoService(byte[] keyBytes, int keyVersion) {
        if (keyBytes == null || keyBytes.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException("Key bytes must be exactly 32 bytes (256 bits)");
        }
        this.secretKey = new SecretKeySpec(keyBytes, AES_ALGORITHM);
        this.currentKeyVersion = keyVersion;
    }

    public AesGcmCryptoService(SecretKey secretKey) {
        this(secretKey, 1);
    }

    public AesGcmCryptoService(SecretKey secretKey, int keyVersion) {
        if (secretKey == null) {
            throw new IllegalArgumentException("SecretKey cannot be null");
        }
        byte[] encoded = secretKey.getEncoded();
        if (encoded != null && encoded.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException("SecretKey must be exactly 32 bytes (256 bits), found: " + encoded.length + " bytes");
        }
        this.secretKey = secretKey;
        this.currentKeyVersion = keyVersion;
    }

    /**
     * Encrypts a plaintext courier OTP using AES-256-GCM with a fresh 12-byte IV.
     *
     * @param plainOtp plaintext OTP string
     * @return {@link EncryptedOtpData} containing Base64 ciphertext, IV, tag, and key version
     */
    public EncryptedOtpData encrypt(String plainOtp) {
        if (plainOtp == null || plainOtp.trim().isEmpty()) {
            throw new IllegalArgumentException("Plaintext OTP cannot be null or empty");
        }

        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, parameterSpec);

            byte[] cipherWithTag = cipher.doFinal(plainOtp.getBytes(StandardCharsets.UTF_8));

            int cipherTextLength = cipherWithTag.length - TAG_LENGTH_BYTES;
            if (cipherTextLength < 0) {
                throw new GeneralSecurityException("Ciphertext output length invalid");
            }

            byte[] cipherBytes = Arrays.copyOfRange(cipherWithTag, 0, cipherTextLength);
            byte[] tagBytes = Arrays.copyOfRange(cipherWithTag, cipherTextLength, cipherWithTag.length);

            String encryptedOtp = Base64.getEncoder().encodeToString(cipherBytes);
            String ivString = Base64.getEncoder().encodeToString(iv);
            String tagString = Base64.getEncoder().encodeToString(tagBytes);

            return new EncryptedOtpData(encryptedOtp, ivString, tagString, currentKeyVersion);
        } catch (GeneralSecurityException e) {
            throw new SecurityException("Failed to encrypt courier OTP: cryptographic error", e);
        }
    }

    /**
     * Decrypts an encrypted courier OTP given its {@link EncryptedOtpData}.
     *
     * @param encryptedData data holder containing Base64 ciphertext, IV, and auth tag
     * @return decrypted plaintext OTP
     */
    public String decrypt(EncryptedOtpData encryptedData) {
        if (encryptedData == null) {
            throw new IllegalArgumentException("EncryptedOtpData cannot be null");
        }
        return decrypt(encryptedData.encryptedOtp(), encryptedData.initializationVector(), encryptedData.authTag());
    }

    /**
     * Decrypts an encrypted courier OTP from stored Base64 components.
     *
     * @param encryptedOtpBase64 Base64 ciphertext
     * @param ivBase64           Base64 12-byte IV
     * @param authTagBase64      Base64 16-byte authentication tag
     * @return decrypted plaintext OTP
     */
    public String decrypt(String encryptedOtpBase64, String ivBase64, String authTagBase64) {
        if (encryptedOtpBase64 == null || ivBase64 == null || authTagBase64 == null) {
            throw new IllegalArgumentException("Encryption components cannot be null");
        }

        byte[] cipherBytes;
        byte[] ivBytes;
        byte[] tagBytes;
        try {
            cipherBytes = Base64.getDecoder().decode(encryptedOtpBase64);
            ivBytes = Base64.getDecoder().decode(ivBase64);
            tagBytes = Base64.getDecoder().decode(authTagBase64);
        } catch (IllegalArgumentException e) {
            throw new SecurityException("Failed to decrypt courier OTP: invalid Base64 encoding", e);
        }

        if (ivBytes.length != IV_LENGTH_BYTES) {
            throw new SecurityException("Failed to decrypt courier OTP: invalid IV length");
        }
        if (tagBytes.length != TAG_LENGTH_BYTES) {
            throw new SecurityException("Failed to decrypt courier OTP: invalid authentication tag length");
        }

        byte[] cipherWithTag = new byte[cipherBytes.length + tagBytes.length];
        System.arraycopy(cipherBytes, 0, cipherWithTag, 0, cipherBytes.length);
        System.arraycopy(tagBytes, 0, cipherWithTag, cipherBytes.length, tagBytes.length);

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(TAG_LENGTH_BITS, ivBytes);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, parameterSpec);

            byte[] plainBytes = cipher.doFinal(cipherWithTag);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new SecurityException("Failed to decrypt courier OTP: data integrity verification failed or key mismatch");
        }
    }

    public int getCurrentKeyVersion() {
        return currentKeyVersion;
    }

    private static byte[] decodeKey(String keyString) {
        if (keyString == null || keyString.trim().isEmpty()) {
            throw new IllegalStateException("Courier OTP master encryption key is not configured. NEXDROP_SECURITY_OTP_KEY must be provided.");
        }
        String trimmed = keyString.trim();

        if (trimmed.startsWith("hex:")) {
            String hexPart = trimmed.substring(4).trim();
            if (hexPart.length() != 64 || !hexPart.matches("^[0-9a-fA-F]{64}$")) {
                throw new IllegalStateException("Invalid hex key format: key with 'hex:' prefix must contain exactly 64 hexadecimal characters (32 bytes)");
            }
            byte[] bytes = new byte[KEY_LENGTH_BYTES];
            for (int i = 0; i < 64; i += 2) {
                bytes[i / 2] = (byte) ((Character.digit(hexPart.charAt(i), 16) << 4)
                        + Character.digit(hexPart.charAt(i + 1), 16));
            }
            return bytes;
        }

        if (trimmed.startsWith("base64:")) {
            String base64Part = trimmed.substring(7).trim();
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(base64Part);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("Invalid base64 key format: key with 'base64:' prefix is not valid Base64", e);
            }
            if (decoded.length != KEY_LENGTH_BYTES) {
                throw new IllegalStateException("Invalid base64 key format: key with 'base64:' prefix must decode to exactly 32 bytes, found: " + decoded.length + " bytes");
            }
            return decoded;
        }

        throw new IllegalStateException("Invalid key format: key must be explicitly prefixed with 'hex:' or 'base64:'");
    }
}
