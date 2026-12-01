package com.pulsegrid.dto.project;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Request payload for {@code POST /api/projects/{id}/members}.
 */
public record AddProjectMemberRequest(
        @NotNull(message = "User ID is required")
        UUID userId
) {
}
