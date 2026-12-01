package com.pulsegrid.dto.alert;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Confirmation payload after dismissing an overdue alert for its current due date.
 */
public record DismissAlertResponse(
        UUID taskId,
        String taskKey,
        LocalDate dismissedForDueDate,
        Instant dismissedAt
) {
}
