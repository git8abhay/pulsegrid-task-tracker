package com.pulsegrid.dto.dashboard;

import java.util.UUID;

/**
 * Per-member workload breakdown across active visible projects.
 */
public record AssigneeWorkloadDto(
        UUID userId,
        String fullName,
        String email,
        String avatarColor,
        long openCount,
        long inProgressCount,
        long overdueCount,
        long completedCount
) {
}
