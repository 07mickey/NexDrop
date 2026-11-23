package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when runner assignment validation fails (e.g. non-runner user, cross-society assignment,
 * self-pickup booking, or ineligible booking state).
 */
public class InvalidRunnerAssignmentException extends RuntimeException {

    public InvalidRunnerAssignmentException(String message) {
        super(message);
    }
}

