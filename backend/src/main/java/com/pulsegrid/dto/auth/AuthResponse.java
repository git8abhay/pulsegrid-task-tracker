package com.pulsegrid.dto.auth;

/**
 * Authentication response containing the signed JWT bearer token and user profile.
 */
public record AuthResponse(
        String token,
        UserSummaryDto user
) {
}
