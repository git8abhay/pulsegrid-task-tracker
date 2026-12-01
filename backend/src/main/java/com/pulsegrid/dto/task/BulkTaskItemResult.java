package com.pulsegrid.dto.task;

import java.util.UUID;

/**
 * Per-task outcome entry returned by bulk operations.
 */
public record BulkTaskItemResult(
        UUID taskId,
        String taskKey,
        boolean success,
        String reason
) {
}
