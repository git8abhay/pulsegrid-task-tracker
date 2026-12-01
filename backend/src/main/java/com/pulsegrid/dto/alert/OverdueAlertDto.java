package com.pulsegrid.dto.alert;

import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Active overdue task alert item.
 */
public record OverdueAlertDto(
        UUID taskId,
        String taskKey,
        UUID projectId,
        String projectKey,
        String projectName,
        String title,
        TaskStatus status,
        TaskPriority priority,
        LocalDate dueDate,
        long daysOverdue,
        boolean assignedToCurrentUser,
        List<UserSummaryDto> assignees
) {
}
