package com.pulsegrid.dto.dashboard;

import com.pulsegrid.domain.enums.TaskStatus;

import java.util.List;
import java.util.Map;

/**
 * Portfolio analytics payload scoped to the caller's visible active projects.
 */
public record DashboardResponse(
        long openTasks,
        long overdueTasks,
        long dueThisWeek,
        long completedThisWeek,
        Map<TaskStatus, Long> byStatus,
        List<AssigneeWorkloadDto> byAssignee,
        List<WeeklyCompletionDto> weeklyCompletions
) {
}
