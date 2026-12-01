package com.pulsegrid.dto.task;

import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;

import java.util.UUID;

/**
 * Filter and sort parameters for database-level task search and CSV export.
 */
public record TaskFilterCriteria(
        String search,
        UUID projectId,
        TaskStatus status,
        UUID assigneeId,
        TaskPriority priority,
        Boolean overdue,
        String sortBy,
        String sortDir
) {
}
