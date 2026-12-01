package com.pulsegrid.dto.task;

import com.pulsegrid.domain.enums.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Request payload for {@code POST /api/projects/{projectId}/tasks}.
 */
public record CreateTaskRequest(
        @NotBlank(message = "Task title is required")
        @Size(max = 255, message = "Task title must not exceed 255 characters")
        String title,

        String description,

        @NotNull(message = "Priority is required")
        TaskPriority priority,

        LocalDate dueDate,

        List<UUID> assigneeIds
) {
}
