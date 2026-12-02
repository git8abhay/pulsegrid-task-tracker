package com.pulsegrid.dto.alert;

import java.util.List;

/**
 * Alert response separating overdue tasks assigned to the caller, team-wide manager visibility,
 * and unread comment @-mentions.
 */
public record AlertsResponse(
        List<OverdueAlertDto> myAlerts,
        List<OverdueAlertDto> teamAlerts,
        int myAlertCount,
        int teamAlertCount,
        List<MentionAlertDto> mentions,
        int unreadMentionCount
) {
    public AlertsResponse(
            List<OverdueAlertDto> myAlerts,
            List<OverdueAlertDto> teamAlerts,
            int myAlertCount,
            int teamAlertCount
    ) {
        this(myAlerts, teamAlerts, myAlertCount, teamAlertCount, List.of(), 0);
    }
}
