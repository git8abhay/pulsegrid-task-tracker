package com.pulsegrid.dto.task;

import java.math.BigDecimal;
import java.util.List;

/**
 * Chronological time entries and aggregate total hours for a task.
 */
public record TaskTimeEntriesResponse(
        List<TaskTimeEntryDto> entries,
        BigDecimal totalHours
) {
}
