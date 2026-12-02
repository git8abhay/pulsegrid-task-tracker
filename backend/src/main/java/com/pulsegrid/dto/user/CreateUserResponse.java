package com.pulsegrid.dto.user;

import com.pulsegrid.domain.enums.Role;

import java.util.List;
import java.util.UUID;

/**
 * Provisioned user payload including initial project assignments and welcome email delivery outcome.
 */
public record CreateUserResponse(
        UUID id,
        String name,
        String email,
        Role role,
        boolean emailSent,
        String message,
        List<String> assignedProjectKeys
) {
    public CreateUserResponse(
            UUID id,
            String name,
            String email,
            Role role,
            boolean emailSent,
            String message
    ) {
        this(id, name, email, role, emailSent, message, List.of());
    }
}
