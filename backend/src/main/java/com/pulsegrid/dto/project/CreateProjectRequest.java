package com.pulsegrid.dto.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload for {@code POST /api/projects}.
 */
public record CreateProjectRequest(
        @NotBlank(message = "Project key is required")
        @Pattern(
                regexp = "^[A-Za-z0-9][A-Za-z0-9-]{1,9}$",
                message = "Project key must be 2-10 alphanumeric or hyphen characters"
        )
        String projectKey,

        @NotBlank(message = "Project name is required")
        @Size(max = 160, message = "Project name must not exceed 160 characters")
        String name,

        String description,

        UUID ownerId
) {
}
