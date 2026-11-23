package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.GenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.dto.HandoverOtpGenerationResult;
import com.nexdrop.domain.delivery.dto.RegenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.exception.InvalidHandoverOtpException;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.HandoverOtp;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Service managing resident Handover OTP generation, BCrypt salted storage,
 * regeneration, and anti-bypass supervisor overrides on locked credentials.
 */
@Service
public class HandoverOtpService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final HandoverOtpRepository handoverOtpRepository;
    private final HandoverOtpGenerator handoverOtpGenerator;
    private final PasswordEncoder passwordEncoder;

    public HandoverOtpService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            HandoverOtpRepository handoverOtpRepository,
            HandoverOtpGenerator handoverOtpGenerator,
            PasswordEncoder passwordEncoder) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.handoverOtpRepository = handoverOtpRepository;
        this.handoverOtpGenerator = handoverOtpGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Generates and persists the initial Handover OTP for a confirmed booking.
     * Enforces single active OTP invariant by superseding any existing active OTP.
     *
     * @param command the generation command
     * @return the result containing the generated plaintext OTP (for one-time resident communication)
     */
    @Transactional
    public HandoverOtpGenerationResult generateInitialOtp(GenerateHandoverOtpCommand command) {
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidHandoverOtpException("Society not found: " + command.societyId()));

        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithLock(command.bookingId(), command.societyId())
                .orElseThrow(() -> new InvalidHandoverOtpException("Booking not found: " + command.bookingId()));

        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidHandoverOtpException("Cannot generate OTP for booking in terminal status: " + booking.getStatus());
        }

        LocalDateTime expiresAt = resolveExpiry(booking, command.expiresAt());

        // Atomically supersede any existing active OTP for this booking
        handoverOtpRepository.supersedeActiveOtps(booking.getId(), society.getId(), HandoverOtpStatus.SUPERSEDED);

        // Generate 6-digit numeric OTP and compute salted BCrypt hash
        String rawOtp = handoverOtpGenerator.generateOtp();
        String otpHash = passwordEncoder.encode(rawOtp);

        HandoverOtp handoverOtp = new HandoverOtp(society, booking, otpHash, expiresAt);
        HandoverOtp saved = handoverOtpRepository.save(handoverOtp);

        return new HandoverOtpGenerationResult(saved.getId(), booking.getId(), rawOtp, expiresAt);
    }

    /**
     * Regenerates a Handover OTP for an active booking.
     * Enforces the Anti-Bypass Rule: if the current OTP is LOCKED, regeneration is prohibited for residents
     * and strictly requires supervisor/staff override (RECEPTION or ADMIN).
     *
     * @param command the regeneration command
     * @return the result containing the newly generated plaintext OTP
     */
    @Transactional
    public HandoverOtpGenerationResult regenerateOtp(RegenerateHandoverOtpCommand command) {
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidHandoverOtpException("Society not found: " + command.societyId()));

        User requestingUser = userRepository.findById(command.requestedByUserId())
                .orElseThrow(() -> new InvalidHandoverOtpException("Requesting user not found: " + command.requestedByUserId()));

        if (!requestingUser.getSociety().getId().equals(society.getId())) {
            throw new InvalidHandoverOtpException("Requesting user does not belong to society: " + society.getId());
        }

        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithLock(command.bookingId(), command.societyId())
                .orElseThrow(() -> new InvalidHandoverOtpException("Booking not found: " + command.bookingId()));

        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidHandoverOtpException("Cannot regenerate OTP for booking in terminal status: " + booking.getStatus());
        }

        // Anti-Bypass Check: If the latest OTP is LOCKED, resident self-service regeneration is blocked
        Optional<HandoverOtp> latestOtp = handoverOtpRepository.findTopBySocietyIdAndBookingIdOrderByCreatedAtDesc(
                society.getId(), booking.getId());

        if (latestOtp.isPresent() && latestOtp.get().isLocked()) {
            boolean isStaffOrSupervisor = requestingUser.getRole() == UserRole.RECEPTION
                    || requestingUser.getRole() == UserRole.ADMIN;
            if (!isStaffOrSupervisor) {
                throw new InvalidHandoverOtpException(
                        "Locked handover OTP cannot be regenerated by resident. Supervisor override (RECEPTION or ADMIN) is required to reset lockout.");
            }
        }

        LocalDateTime expiresAt = resolveExpiry(booking, command.expiresAt());

        // Atomically supersede previous active OTP
        handoverOtpRepository.supersedeActiveOtps(booking.getId(), society.getId(), HandoverOtpStatus.SUPERSEDED);

        // Generate fresh 6-digit OTP and compute BCrypt hash
        String rawOtp = handoverOtpGenerator.generateOtp();
        String otpHash = passwordEncoder.encode(rawOtp);

        HandoverOtp freshOtp = new HandoverOtp(society, booking, otpHash, expiresAt);
        HandoverOtp saved = handoverOtpRepository.save(freshOtp);

        return new HandoverOtpGenerationResult(saved.getId(), booking.getId(), rawOtp, expiresAt);
    }

    /**
     * Finds the active HandoverOtp for a booking, if present.
     */
    @Transactional(readOnly = true)
    public Optional<HandoverOtp> getActiveOtpForBooking(Long societyId, Long bookingId) {
        return handoverOtpRepository.findBySocietyIdAndActiveBookingId(societyId, bookingId);
    }

    private LocalDateTime resolveExpiry(DeliveryBooking booking, LocalDateTime requestedExpiry) {
        if (requestedExpiry != null) {
            return requestedExpiry;
        }
        LocalDateTime now = LocalDateTime.now();
        if (booking.getSlot() != null) {
            LocalDateTime slotEnd = LocalDateTime.of(booking.getSlot().getSlotDate(), booking.getSlot().getEndTime());
            if (slotEnd.isAfter(now)) {
                return slotEnd;
            }
            // If the slot window has already elapsed (e.g., late deliveries or off-hours intake),
            // provide a grace window so the OTP is never created pre-expired.
            return now.plusHours(2);
        }
        return now.plusHours(24);
    }
}

