package com.nexdrop.domain.delivery.dto;

import java.util.List;

/**
 * Command executed by an assigned runner at the doorstep to verify the resident's Handover OTP
 * and record individual parcel outcomes atomically.
 */
public record VerifyHandoverOtpCommand(
        Long societyId,
        Long assignmentId,
        Long bookingId,
        Long runnerId,
        String rawOtp,
        String runnerNotes,
        List<ParcelOutcomeItem> parcelOutcomes
) {
    public VerifyHandoverOtpCommand {
        if (societyId == null) throw new IllegalArgumentException("societyId must not be null");
        if (assignmentId == null) throw new IllegalArgumentException("assignmentId must not be null");
        if (bookingId == null) throw new IllegalArgumentException("bookingId must not be null");
        if (runnerId == null) throw new IllegalArgumentException("runnerId must not be null");
        if (rawOtp == null || rawOtp.isBlank()) throw new IllegalArgumentException("rawOtp must not be null or blank");
        if (parcelOutcomes == null) parcelOutcomes = List.of();
    }

    @Override
    public String toString() {
        return "VerifyHandoverOtpCommand{" +
                "societyId=" + societyId +
                ", assignmentId=" + assignmentId +
                ", bookingId=" + bookingId +
                ", runnerId=" + runnerId +
                ", rawOtp=[REDACTED]" +
                ", runnerNotes='" + runnerNotes + '\'' +
                ", outcomeCount=" + (parcelOutcomes != null ? parcelOutcomes.size() : 0) +
                '}';
    }
}

