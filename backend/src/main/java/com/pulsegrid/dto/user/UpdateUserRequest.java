package com.pulsegrid.dto.user;

import com.pulsegrid.domain.enums.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Manager-submitted payload to update a team member's name, role, and assigned projects.
 */
public record UpdateUserRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name cannot exceed 120 characters")
        String name,

        @NotNull(message = "Role is required")
        Role role,

        List<UUID> projectIds
) {
}
