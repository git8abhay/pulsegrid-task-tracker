package com.pulsegrid.dto.task;

import java.math.BigDecimal;

/**
 * Response returned when logging a new time entry against a task.
 */
public record CreateTimeEntryResponse(
        TaskTimeEntryDto entry,
        BigDecimal totalHours
) {
}
