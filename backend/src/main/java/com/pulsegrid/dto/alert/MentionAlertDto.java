package com.pulsegrid.dto.alert;

import java.time.Instant;
import java.util.UUID;

/**
 * Unread @-mention alert payload surfaced alongside overdue alerts.
 */
public record MentionAlertDto(
        UUID mentionId,
        UUID commentId,
        UUID taskId,
        String taskKey,
        UUID projectId,
        String projectKey,
        String projectName,
        String taskTitle,
        UUID mentionedByUserId,
        String mentionedByName,
        String commentText,
        Instant createdAt
) {
}
