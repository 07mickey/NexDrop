package com.nexdrop.exception;

import com.nexdrop.common.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import com.nexdrop.domain.specialrequest.exception.InvalidSpecialRequestStateException;
import com.nexdrop.domain.specialrequest.exception.SpecialRequestNotFoundException;
import com.nexdrop.domain.parcel.exception.DuplicateParcelException;
import com.nexdrop.domain.parcel.exception.ParcelAccessDeniedException;
import com.nexdrop.domain.delivery.exception.DuplicateActiveParcelBookingException;
import com.nexdrop.domain.delivery.exception.HandoverOtpExpiredException;
import com.nexdrop.domain.delivery.exception.HandoverOtpLockedException;
import com.nexdrop.domain.delivery.exception.InvalidBookingConfigurationException;
import com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException;
import com.nexdrop.domain.delivery.exception.InvalidHandoverOtpException;
import com.nexdrop.domain.delivery.exception.InvalidRunnerAssignmentException;
import com.nexdrop.domain.delivery.exception.IllegalBookingStateException;
import com.nexdrop.domain.delivery.exception.MismatchedIdempotencyPayloadException;
import com.nexdrop.domain.delivery.exception.SlotCapacityExceededException;

/**
 * Centralized REST API exception handler.
 * Maps exceptions to standardized ErrorResponse JSON payloads.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({ResourceNotFoundException.class, SpecialRequestNotFoundException.class})
    public ResponseEntity<ErrorResponse> handleResourceNotFound(RuntimeException ex, HttpServletRequest request) {
        log.warn("Resource not found: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.NOT_FOUND.value(),
            HttpStatus.NOT_FOUND.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationErrors(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
            .map(FieldError::getDefaultMessage)
            .toList();

        log.warn("Validation error on path {}: {}", request.getRequestURI(), fieldErrors);
        ErrorResponse response = new ErrorResponse(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            "Validation failed for request parameters",
            request.getRequestURI(),
            fieldErrors
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimitExceeded(RateLimitExceededException ex, HttpServletRequest request) {
        log.warn("Rate limit exceeded on path {}: {}", request.getRequestURI(), ex.getMessage());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.TOO_MANY_REQUESTS.value(),
            HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(response);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParams(org.springframework.web.bind.MissingServletRequestParameterException ex, HttpServletRequest request) {
        log.warn("Missing parameter on path {}: {}", request.getRequestURI(), ex.getMessage());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
        log.warn("Authentication failed: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.UNAUTHORIZED.value(),
            HttpStatus.UNAUTHORIZED.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ErrorResponse> handleDisabledAccount(DisabledException ex, HttpServletRequest request) {
        log.warn("Account disabled: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.FORBIDDEN.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.FORBIDDEN.getReasonPhrase(),
            (ex.getMessage() != null && !ex.getMessage().isBlank()) ? ex.getMessage() : "Access denied: Insufficient permissions for this resource",
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    @ExceptionHandler(ParcelAccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleParcelAccessDenied(ParcelAccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied on parcel: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.FORBIDDEN.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    @ExceptionHandler({
        DuplicateParcelException.class,
        DuplicateActiveParcelBookingException.class,
        MismatchedIdempotencyPayloadException.class,
        SlotCapacityExceededException.class
    })
    public ResponseEntity<ErrorResponse> handleConflictExceptions(RuntimeException ex, HttpServletRequest request) {
        log.warn("Conflict exception: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.CONFLICT.value(),
            HttpStatus.CONFLICT.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler({
        InvalidBookingConfigurationException.class,
        IllegalBookingStateException.class,
        InvalidRunnerAssignmentException.class,
        InvalidDeliveryAttemptException.class,
        InvalidHandoverOtpException.class,
        InvalidSpecialRequestStateException.class
    })
    public ResponseEntity<ErrorResponse> handleDeliveryBadRequestExceptions(RuntimeException ex, HttpServletRequest request) {
        log.warn("Delivery bad request exception: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(HandoverOtpLockedException.class)
    public ResponseEntity<ErrorResponse> handleHandoverOtpLocked(HandoverOtpLockedException ex, HttpServletRequest request) {
        log.warn("Handover OTP locked: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.LOCKED.value(),
            HttpStatus.LOCKED.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.LOCKED).body(response);
    }

    @ExceptionHandler(HandoverOtpExpiredException.class)
    public ResponseEntity<ErrorResponse> handleHandoverOtpExpired(HandoverOtpExpiredException ex, HttpServletRequest request) {
        log.warn("Handover OTP expired: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.GONE.value(),
            HttpStatus.GONE.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.GONE).body(response);
    }

    @ExceptionHandler(NexDropException.class)
    public ResponseEntity<ErrorResponse> handleNexDropException(NexDropException ex, HttpServletRequest request) {
        log.warn("Domain exception: {} | Path: {}", ex.getMessage(), request.getRequestURI());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> handleIllegalArgumentOrState(Exception ex, HttpServletRequest request) {
        log.warn("Invalid request argument/state on path {}: {}", request.getRequestURI(), ex.getMessage());
        ErrorResponse response = new ErrorResponse(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatusException(ResponseStatusException ex, HttpServletRequest request) {
        log.warn("Response status exception on path {}: {}", request.getRequestURI(), ex.getReason());
        ErrorResponse response = new ErrorResponse(
            ex.getStatusCode().value(),
            ex.getStatusCode().toString(),
            ex.getReason() != null ? ex.getReason() : ex.getMessage(),
            request.getRequestURI()
        );
        return ResponseEntity.status(ex.getStatusCode()).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnhandledException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled internal server error on path {}: ", request.getRequestURI(), ex);
        ErrorResponse response = new ErrorResponse(
            HttpStatus.INTERNAL_SERVER_ERROR.value(),
            HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
            "An unexpected error occurred. Please contact system support.",
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}

