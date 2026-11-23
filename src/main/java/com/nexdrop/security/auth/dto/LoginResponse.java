package com.nexdrop.security.auth.dto;

/**
 * Authentication response carrying JWT access token and user profile.
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserProfileResponse user
) {
    public LoginResponse(String accessToken, long expiresIn, UserProfileResponse user) {
        this(accessToken, "Bearer", expiresIn, user);
    }
}

