package com.nexdrop.domain.delivery.service;

import org.springframework.stereotype.Component;
import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * Cryptographically secure generator for 6-digit numeric resident Handover OTP credentials.
 * Preserves leading zeros and uses java.security.SecureRandom.
 */
@Component
public class HandoverOtpGenerator {

    private static final int OTP_BOUND = 1_000_000;
    private static final Pattern SIX_DIGIT_PATTERN = Pattern.compile("^[0-9]{6}$");

    private final SecureRandom secureRandom;

    public HandoverOtpGenerator() {
        this.secureRandom = new SecureRandom();
    }

    public HandoverOtpGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom != null ? secureRandom : new SecureRandom();
    }

    /**
     * Generates a random 6-digit numeric string formatted as %06d, preserving leading zeros.
     *
     * @return 6-digit numeric string (e.g. "004812", "938102")
     */
    public String generateOtp() {
        int randomValue = secureRandom.nextInt(OTP_BOUND);
        return String.format("%06d", randomValue);
    }

    /**
     * Validates whether a candidate string is a valid 6-digit numeric OTP.
     *
     * @param otp candidate OTP string
     * @return true if candidate matches exactly 6 decimal digits
     */
    public boolean isValidOtpFormat(String otp) {
        return otp != null && SIX_DIGIT_PATTERN.matcher(otp).matches();
    }
}

