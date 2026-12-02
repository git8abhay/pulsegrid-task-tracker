package com.pulsegrid.dto.user;

import com.pulsegrid.domain.enums.Role;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Manager-facing directory row showing workspace role, assigned active projects, and active task load.
 */
public record TeamMemberOverviewDto(
        UUID id,
        String email,
        String fullName,
        Role role,
        String avatarColor,
        Instant createdAt,
        List<String> assignedProjectKeys,
        int assignedProjectCount,
        long activeTaskCount
) {
}
