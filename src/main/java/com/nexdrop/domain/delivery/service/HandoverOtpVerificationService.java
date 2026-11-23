package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.HandoverVerificationResult;
import com.nexdrop.domain.delivery.dto.VerifyHandoverOtpCommand;
import com.nexdrop.domain.delivery.exception.HandoverOtpExpiredException;
import com.nexdrop.domain.delivery.exception.HandoverOtpLockedException;
import com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException;
import com.nexdrop.domain.delivery.exception.InvalidHandoverOtpException;
import com.nexdrop.domain.delivery.model.AttemptStatus;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryAttempt;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.HandoverOtp;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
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
 * Trusted verification boundary for resident Handover OTP credentials.
 * Coordinates BCrypt verification, failure counter incrementation, lockout at 3 attempts,
 * and delivery completion state updates via trusted internal coordination.
 */
@Service
public class HandoverOtpVerificationService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final DeliveryAssignmentRepository deliveryAssignmentRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final HandoverOtpRepository handoverOtpRepository;
    private final DeliveryAttemptService deliveryAttemptService;
    private final PasswordEncoder passwordEncoder;

    public HandoverOtpVerificationService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            DeliveryAssignmentRepository deliveryAssignmentRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            HandoverOtpRepository handoverOtpRepository,
            DeliveryAttemptService deliveryAttemptService,
            PasswordEncoder passwordEncoder) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.deliveryAssignmentRepository = deliveryAssignmentRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.handoverOtpRepository = handoverOtpRepository;
        this.deliveryAttemptService = deliveryAttemptService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Verifies resident Handover OTP and completes delivery execution atomically.
     * Enforces Invariant C8 (assignment, booking, runner, society match).
     * Commits failure counter and lockout status even when verification exceptions are thrown.
     *
     * @param command the verify handover command
     * @return result of verification and delivery execution
     */
    @Transactional(noRollbackFor = {
            InvalidHandoverOtpException.class,
            HandoverOtpLockedException.class,
            HandoverOtpExpiredException.class
    })
    public HandoverVerificationResult verifyAndCompleteDoorstepDelivery(VerifyHandoverOtpCommand command) {
        // 1. Validate tenant society
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Society not found: " + command.societyId()));

        // 2. Validate runner
        User runner = userRepository.findById(command.runnerId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Runner not found: " + command.runnerId()));
        if (!runner.getSociety().getId().equals(society.getId())) {
            throw new InvalidDeliveryAttemptException("Runner does not belong to society: " + society.getId());
        }
        if (runner.getRole() != UserRole.RUNNER) {
            throw new InvalidDeliveryAttemptException("User " + command.runnerId() + " does not have the RUNNER role");
        }

        // 3. Validate assignment
        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(command.assignmentId(), command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Assignment not found: " + command.assignmentId()));

        if (!assignment.isActive()) {
            throw new InvalidDeliveryAttemptException("Cannot verify OTP against inactive assignment: " + assignment.getStatus());
        }

        // 4. Enforce C8 Invariant (Delivery Attempt Runner and Booking Consistency)
        if (!assignment.getBooking().getId().equals(command.bookingId())) {
            throw new InvalidDeliveryAttemptException("Booking " + command.bookingId()
                    + " does not match assignment booking " + assignment.getBooking().getId() + " (C8 violation)");
        }
        if (!assignment.getRunner().getId().equals(command.runnerId())) {
            throw new InvalidDeliveryAttemptException("Runner " + command.runnerId()
                    + " does not match assigned runner " + assignment.getRunner().getId() + " (C8 violation)");
        }

        // 5. Acquire pessimistic write lock on DeliveryBooking
        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithLock(command.bookingId(), command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Booking not found: " + command.bookingId()));

        if (booking.getStatus() == BookingStatus.COMPLETED || booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidDeliveryAttemptException("Cannot verify OTP on booking in terminal status: " + booking.getStatus());
        }

        // 6. Acquire pessimistic write lock on active HandoverOtp
        Optional<HandoverOtp> activeOtpOpt = handoverOtpRepository.findActiveByBookingIdAndSocietyIdWithLock(
                booking.getId(), society.getId());

        if (activeOtpOpt.isEmpty()) {
            // Check past records to give accurate, secure error classification
            Optional<HandoverOtp> latestPast = handoverOtpRepository.findTopBySocietyIdAndBookingIdOrderByCreatedAtDesc(
                    society.getId(), booking.getId());
            if (latestPast.isPresent()) {
                HandoverOtp past = latestPast.get();
                if (past.getStatus() == HandoverOtpStatus.LOCKED) {
                    throw new HandoverOtpLockedException("Handover OTP is locked due to 3 failed attempts");
                }
                if (past.getStatus() == HandoverOtpStatus.VERIFIED) {
                    throw new InvalidHandoverOtpException("Handover OTP has already been verified and consumed");
                }
                if (past.getStatus() == HandoverOtpStatus.EXPIRED) {
                    throw new HandoverOtpExpiredException("Handover OTP has expired on: " + past.getExpiresAt());
                }
            }
            throw new InvalidHandoverOtpException("No active handover OTP found for booking: " + booking.getId());
        }

        HandoverOtp otp = activeOtpOpt.get();

        // 7. Expiry Check
        LocalDateTime now = LocalDateTime.now();
        if (otp.isExpired(now)) {
            otp.expire();
            handoverOtpRepository.saveAndFlush(otp);
            throw new HandoverOtpExpiredException("Handover OTP has expired on: " + otp.getExpiresAt());
        }

        // 8. Lockout Check
        if (otp.isLocked() || otp.getAttemptsCount() >= otp.getMaxAttempts()) {
            throw new HandoverOtpLockedException("Handover OTP is locked due to previous failed attempts");
        }

        // 9. BCrypt Hash Verification
        boolean matches = passwordEncoder.matches(command.rawOtp(), otp.getOtpHash());

        if (!matches) {
            otp.incrementAttempts();
            if (otp.getAttemptsCount() >= otp.getMaxAttempts()) {
                otp.lock();
                handoverOtpRepository.saveAndFlush(otp);

                // Persist INCORRECT_OTP_LIMIT audit record
                deliveryAttemptService.recordLockoutAttempt(assignment, booking, runner, command.runnerNotes());
                throw new HandoverOtpLockedException("Handover OTP locked due to 3 failed attempts");
            } else {
                handoverOtpRepository.saveAndFlush(otp);
                throw new InvalidHandoverOtpException(
                        "Invalid handover OTP. Attempt " + otp.getAttemptsCount() + " of " + otp.getMaxAttempts());
            }
        }

        // 10. Successful verification: consume OTP atomically
        otp.verify(runner, now);
        handoverOtpRepository.saveAndFlush(otp);

        // 11. Determine attempt status
        AttemptStatus attemptStatus = AttemptStatus.SUCCESSFUL_HANDOVER;
        if (command.parcelOutcomes() != null && !command.parcelOutcomes().isEmpty()) {
            boolean hasDelivered = command.parcelOutcomes().stream()
                    .anyMatch(i -> i.itemDeliveryStatus() == ItemDeliveryStatus.DELIVERED);
            boolean hasNonDelivered = command.parcelOutcomes().stream()
                    .anyMatch(i -> i.itemDeliveryStatus() == ItemDeliveryStatus.FAILED_DAMAGED
                            || i.itemDeliveryStatus() == ItemDeliveryStatus.REJECTED_BY_RESIDENT);
            if (hasDelivered && hasNonDelivered) {
                attemptStatus = AttemptStatus.PARTIAL_HANDOVER;
            }
        }

        // 12. Delegate to trusted execution boundary
        DeliveryAttempt attempt = deliveryAttemptService.executeVerifiedHandover(
                assignment,
                booking,
                runner,
                attemptStatus,
                command.runnerNotes(),
                command.parcelOutcomes()
        );

        return new HandoverVerificationResult(
                attempt.getId(),
                booking.getId(),
                attempt.getAttemptStatus(),
                "Handover OTP verified successfully and delivery recorded"
        );
    }
}
