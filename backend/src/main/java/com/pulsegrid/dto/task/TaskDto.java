package com.pulsegrid.dto.task;

import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Full task payload including assignees, blocking prerequisites, and legal status moves.
 */
public record TaskDto(
        UUID id,
        String taskKey,
        UUID projectId,
        String projectKey,
        String projectName,
        String title,
        String description,
        TaskStatus status,
        TaskStatus previousStatusBeforeBlock,
        TaskPriority priority,
        LocalDate dueDate,
        boolean overdue,
        List<UserSummaryDto> assignees,
        List<TaskBlockerDto> blockers,
        List<TaskStatus> allowedTransitions,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt
) {
}
