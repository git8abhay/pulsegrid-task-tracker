package com.pulsegrid.dto.task;

import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Full task payload including assignees, blocking prerequisites, legal status moves, and logged hours.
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
        Instant completedAt,
        BigDecimal totalLoggedHours
) {
    public TaskDto(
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
        this(
                id,
                taskKey,
                projectId,
                projectKey,
                projectName,
                title,
                description,
                status,
                previousStatusBeforeBlock,
                priority,
                dueDate,
                overdue,
                assignees,
                blockers,
                allowedTransitions,
                createdAt,
                updatedAt,
                completedAt,
                BigDecimal.ZERO
        );
    }
}
