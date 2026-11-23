package com.nexdrop.security.crypto;

/**
 * Immutable value object holding AES-256-GCM encrypted courier OTP metadata.
 * Matches storage columns in courier_otp_delegations table.
 *
 * @param encryptedOtp         Base64 encoded ciphertext
 * @param initializationVector Base64 encoded 12-byte GCM initialization vector
 * @param authTag              Base64 encoded 16-byte GCM authentication tag
 * @param keyVersion           Master encryption key version
 */
public record EncryptedOtpData(
        String encryptedOtp,
        String initializationVector,
        String authTag,
        int keyVersion
) {
    @Override
    public String toString() {
        return "EncryptedOtpData[encryptedOtp=***, initializationVector=" + initializationVector
                + ", authTag=" + authTag + ", keyVersion=" + keyVersion + "]";
    }
}

