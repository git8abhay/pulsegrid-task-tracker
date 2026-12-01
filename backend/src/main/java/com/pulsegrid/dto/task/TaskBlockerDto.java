package com.pulsegrid.dto.task;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;

import java.util.UUID;

/**
 * Lightweight summary of a blocking prerequisite task.
 */
public record TaskBlockerDto(
        UUID id,
        String taskKey,
        String title,
        TaskStatus status,
        TaskPriority priority
) {
    public static TaskBlockerDto from(Task task) {
        return new TaskBlockerDto(
                task.getId(),
                task.getTaskKey(),
                task.getTitle(),
                task.getStatus(),
                task.getPriority()
        );
    }
}
