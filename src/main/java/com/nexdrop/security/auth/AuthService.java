package com.nexdrop.security.auth;

import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import com.nexdrop.security.auth.dto.LoginRequest;
import com.nexdrop.security.auth.dto.LoginResponse;
import com.nexdrop.security.auth.dto.UserProfileResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Service managing user authentication, credential verification, and profile retrieval.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            LoginRateLimiter loginRateLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginRateLimiter = loginRateLimiter;
    }

    /**
     * Authenticates a user by phone number and password, generating a signed JWT access token.
     *
     * @param request the login request payload
     * @return login response containing JWT access token and user profile
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        return login(request, "unknown");
    }

    /**
     * Authenticates a user by phone number and password with rate limiting protection.
     *
     * @param request the login request payload
     * @param clientIp caller IP address
     * @return login response containing JWT access token and user profile
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request, String clientIp) {
        String phone = request.phoneNumber().trim();

        // 1. Defend against brute force before executing DB lookup or password hashing
        loginRateLimiter.checkRateLimit(clientIp, phone);

        try {
            User user = findUserForLogin(request.societyId(), phone, request.password())
                    .orElseThrow(() -> new BadCredentialsException("Invalid phone number or password"));

            if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throw new BadCredentialsException("Invalid phone number or password");
            }

            if (!user.isActive()) {
                throw new DisabledException("User account is inactive. Please contact your society administrator.");
            }

            if (request.expectedRole() != null && user.getRole() != request.expectedRole()) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Access denied: Account role " + user.getRole() + " is not authorized for the " + request.expectedRole() + " portal."
                );
            }

            // Successful authentication clears phone failure count
            loginRateLimiter.recordSuccess(clientIp, phone);

            String accessToken = jwtTokenService.generateToken(user.getId(), user.getSociety().getId(), user.getRole());
            UserProfileResponse profile = UserProfileResponse.fromUser(user);

            return new LoginResponse(accessToken, jwtTokenService.getExpirationSeconds(), profile);
        } catch (BadCredentialsException ex) {
            loginRateLimiter.recordFailure(clientIp, phone);
            throw ex;
        }
    }

    /**
     * Retrieves the profile of the currently authenticated principal.
     *
     * @param principal the authenticated NexDrop security principal
     * @return the user profile response
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(NexDropPrincipal principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + principal.userId()));

        if (!user.getSociety().getId().equals(principal.societyId())) {
            throw new IllegalStateException("Security principal society does not match database record");
        }

        return UserProfileResponse.fromUser(user);
    }

    private Optional<User> findUserForLogin(Long societyId, String phone, String rawPassword) {
        if (societyId != null) {
            return userRepository.findBySocietyIdAndPhoneNumber(societyId, phone);
        }

        List<User> users = userRepository.findByPhoneNumber(phone);
        if (users.isEmpty()) {
            return Optional.empty();
        }
        if (users.size() == 1) {
            return Optional.of(users.get(0));
        }

        // Multiple accounts with same phone number across different societies:
        // Match against password if only one matches
        return users.stream()
                .filter(u -> passwordEncoder.matches(rawPassword, u.getPasswordHash()))
                .findFirst();
    }
}

