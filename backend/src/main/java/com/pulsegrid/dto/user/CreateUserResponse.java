package com.pulsegrid.dto.user;

import com.pulsegrid.domain.enums.Role;

import java.util.UUID;

/**
 * Provisioned user payload including welcome email delivery outcome.
 */
public record CreateUserResponse(
        UUID id,
        String name,
        String email,
        Role role,
        boolean emailSent,
        String message
) {
}
