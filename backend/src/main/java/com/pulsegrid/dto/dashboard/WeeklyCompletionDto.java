package com.pulsegrid.dto.dashboard;

import java.time.LocalDate;

/**
 * Single weekly bucket in the 8-week task completion time series.
 */
public record WeeklyCompletionDto(
        LocalDate weekStart,
        String weekLabel,
        long completedCount
) {
}
