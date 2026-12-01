package com.pulsegrid.dto.project;

import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Detailed project payload including members and status summary counts.
 */
public record ProjectDetailDto(
        UUID id,
        String projectKey,
        String name,
        String description,
        UserSummaryDto owner,
        boolean archived,
        int taskSequence,
        List<ProjectMemberDto> members,
        Map<TaskStatus, Long> taskCounts,
        long totalTasks,
        Instant createdAt,
        Instant updatedAt
) {
}
