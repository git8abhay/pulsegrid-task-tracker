package com.pulsegrid.dto.alert;

import java.util.List;

/**
 * Overdue alert response separating alerts assigned to the caller from team-wide manager visibility.
 */
public record AlertsResponse(
        List<OverdueAlertDto> myAlerts,
        List<OverdueAlertDto> teamAlerts,
        int myAlertCount,
        int teamAlertCount
) {
}
