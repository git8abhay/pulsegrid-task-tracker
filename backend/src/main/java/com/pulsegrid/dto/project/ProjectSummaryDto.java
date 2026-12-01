package com.pulsegrid.dto.project;

import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Project summary card representation returned by {@code GET /api/projects}.
 */
public record ProjectSummaryDto(
        UUID id,
        String projectKey,
        String name,
        String description,
        UserSummaryDto owner,
        boolean archived,
        int taskSequence,
        long memberCount,
        Map<TaskStatus, Long> taskCounts,
        long totalTasks,
        Instant createdAt,
        Instant updatedAt
) {
}
