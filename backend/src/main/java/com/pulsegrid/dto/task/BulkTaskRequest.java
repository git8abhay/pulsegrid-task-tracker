package com.pulsegrid.dto.task;

import com.pulsegrid.domain.enums.TaskStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Request payload for executing a bulk mutation across multiple tasks.
 */
public record BulkTaskRequest(
        @NotEmpty(message = "At least one taskId is required")
        List<@NotNull(message = "taskId must not be null") UUID> taskIds,

        @NotNull(message = "action is required")
        BulkTaskAction action,

        TaskStatus status,
        UUID userId,
        LocalDate dueDate
) {
}
