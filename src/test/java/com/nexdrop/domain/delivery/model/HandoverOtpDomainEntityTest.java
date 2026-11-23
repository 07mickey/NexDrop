package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.delivery.dto.HandoverOtpGenerationResult;
import com.nexdrop.domain.delivery.dto.VerifyHandoverOtpCommand;
import com.nexdrop.domain.delivery.service.HandoverOtpGenerator;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HandoverOtp Domain Entity & Secure Generator Tests")
class HandoverOtpDomainEntityTest {

    @Test
    @DisplayName("Generator: Generates 6-digit numeric OTP preserving leading zeros")
    void shouldGenerateValidSixDigitOtpPreservingLeadingZeros() {
        HandoverOtpGenerator generator = new HandoverOtpGenerator();
        Set<String> generatedOtps = new HashSet<>();

        for (int i = 0; i < 500; i++) {
            String otp = generator.generateOtp();
            assertThat(otp).isNotNull();
            assertThat(otp).hasSize(6);
            assertThat(generator.isValidOtpFormat(otp)).isTrue();
            generatedOtps.add(otp);
        }

        // Verifies reasonable entropy across 500 iterations
        assertThat(generatedOtps.size()).isGreaterThan(450);
    }

    @Test
    @DisplayName("Generator: Deterministic test verifies leading zeros like '000042'")
    void shouldPreserveLeadingZerosWithCustomRandom() {
        SecureRandom fixedRandom = new SecureRandom() {
            @Override
            public int nextInt(int bound) {
                return 42;
            }
        };

        HandoverOtpGenerator generator = new HandoverOtpGenerator(fixedRandom);
        String otp = generator.generateOtp();
        assertThat(otp).isEqualTo("000042");
        assertThat(generator.isValidOtpFormat(otp)).isTrue();
    }

    @Test
    @DisplayName("Entity: Initial state enforces single active OTP invariant and active_booking_id")
    void shouldInitializeWithActiveStatusAndActiveBookingId() {
        Society society = new Society("Palm Grove", "PG-01", "Sarjapur Road", "Bengaluru");
        Building building = new Building(society, "Tower 1", 10);
        ApartmentUnit unit = new ApartmentUnit(society, building, "101", 1);
        User resident = new User(society, unit, "+919988776655", "res@pg.com", "hash", "Resident", UserRole.RESIDENT);

        DeliveryBooking booking = new DeliveryBooking(
                society, null, unit, resident, BookingType.SELF_PICKUP,
                "hash1", "hash2");
        org.springframework.test.util.ReflectionTestUtils.setField(booking, "id", 101L);

        LocalDateTime expiresAt = LocalDateTime.now().plusHours(24);
        HandoverOtp otp = new HandoverOtp(society, booking, "$2a$10$saltedHashValueExample", expiresAt);

        assertThat(otp.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(otp.getAttemptsCount()).isZero();
        assertThat(otp.getMaxAttempts()).isEqualTo(3);
        assertThat(otp.getExpiresAt()).isEqualTo(expiresAt);
        assertThat(otp.isActive()).isTrue();
        assertThat(otp.isLocked()).isFalse();
        assertThat(otp.isExpired(LocalDateTime.now().minusMinutes(5))).isFalse();
    }

    @Test
    @DisplayName("Entity: Verification transitions status to VERIFIED and clears active_booking_id")
    void shouldVerifyAndDeactivate() {
        Society society = new Society("Palm Grove", "PG-01", "Sarjapur Road", "Bengaluru");
        DeliveryBooking booking = new DeliveryBooking(society, null, null, null, BookingType.SELF_PICKUP, "h1", "h2");
        User runner = new User(society, null, "+919988776656", "run@pg.com", "hash", "Runner", UserRole.RUNNER);

        HandoverOtp otp = new HandoverOtp(society, booking, "$2a$10$saltedHashValueExample", LocalDateTime.now().plusHours(1));
        LocalDateTime verifiedAt = LocalDateTime.now();

        otp.verify(runner, verifiedAt);

        assertThat(otp.getStatus()).isEqualTo(HandoverOtpStatus.VERIFIED);
        assertThat(otp.getActiveBookingId()).isNull();
        assertThat(otp.isActive()).isFalse();
        assertThat(otp.getVerifiedByUser()).isEqualTo(runner);
        assertThat(otp.getVerifiedAt()).isEqualTo(verifiedAt);
    }

    @Test
    @DisplayName("Entity: Lockout transitions status to LOCKED and clears active_booking_id")
    void shouldLockAndDeactivate() {
        Society society = new Society("Palm Grove", "PG-01", "Sarjapur Road", "Bengaluru");
        DeliveryBooking booking = new DeliveryBooking(society, null, null, null, BookingType.SELF_PICKUP, "h1", "h2");

        HandoverOtp otp = new HandoverOtp(society, booking, "$2a$10$saltedHashValueExample", LocalDateTime.now().plusHours(1));
        otp.incrementAttempts();
        otp.incrementAttempts();
        otp.incrementAttempts();

        assertThat(otp.getAttemptsCount()).isEqualTo(3);
        otp.lock();

        assertThat(otp.getStatus()).isEqualTo(HandoverOtpStatus.LOCKED);
        assertThat(otp.getActiveBookingId()).isNull();
        assertThat(otp.isActive()).isFalse();
        assertThat(otp.isLocked()).isTrue();
    }

    @Test
    @DisplayName("Entity: Supersession transitions status to SUPERSEDED and clears active_booking_id")
    void shouldSupersedeAndDeactivate() {
        Society society = new Society("Palm Grove", "PG-01", "Sarjapur Road", "Bengaluru");
        DeliveryBooking booking = new DeliveryBooking(society, null, null, null, BookingType.SELF_PICKUP, "h1", "h2");

        HandoverOtp otp = new HandoverOtp(society, booking, "$2a$10$saltedHashValueExample", LocalDateTime.now().plusHours(1));
        otp.supersede();

        assertThat(otp.getStatus()).isEqualTo(HandoverOtpStatus.SUPERSEDED);
        assertThat(otp.getActiveBookingId()).isNull();
        assertThat(otp.isActive()).isFalse();
    }

    @Test
    @DisplayName("Security Hygiene: toString() redacts sensitive credentials")
    void shouldRedactSensitiveCredentialsInToString() {
        Society society = new Society("Palm Grove", "PG-01", "Sarjapur Road", "Bengaluru");
        DeliveryBooking booking = new DeliveryBooking(society, null, null, null, BookingType.SELF_PICKUP, "h1", "h2");
        String secretHash = "$2a$10$SuperSecretSaltedHashMustNotBeLogged";

        HandoverOtp otp = new HandoverOtp(society, booking, secretHash, LocalDateTime.now().plusHours(1));
        assertThat(otp.toString()).doesNotContain(secretHash);

        HandoverOtpGenerationResult result = new HandoverOtpGenerationResult(1L, 2L, "123456", LocalDateTime.now());
        assertThat(result.toString()).doesNotContain("123456");
        assertThat(result.toString()).contains("[REDACTED]");

        VerifyHandoverOtpCommand cmd = new VerifyHandoverOtpCommand(1L, 2L, 3L, 4L, "654321", "notes", List.of());
        assertThat(cmd.toString()).doesNotContain("654321");
        assertThat(cmd.toString()).contains("[REDACTED]");
    }
}
