package com.pulsegrid.dto.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload for {@code PUT /api/projects/{id}}.
 */
public record UpdateProjectRequest(
        @NotBlank(message = "Project name is required")
        @Size(max = 160, message = "Project name must not exceed 160 characters")
        String name,

        String description,

        UUID ownerId
) {
}
