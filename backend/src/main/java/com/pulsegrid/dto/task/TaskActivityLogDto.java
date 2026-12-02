package com.pulsegrid.dto.task;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Immutable timeline entry representation returned by {@code GET /api/tasks/{taskId}/timeline}
 * and {@code POST /api/tasks/{taskId}/comments}.
 */
public record TaskActivityLogDto(
        UUID id,
        UUID taskId,
        UserSummaryDto actor,
        ActivityEventType eventType,
        String fieldName,
        String oldValue,
        String newValue,
        String commentText,
        Instant createdAt,
        List<TaskCommentMentionDto> mentions
) {
    public TaskActivityLogDto(
            UUID id,
            UUID taskId,
            UserSummaryDto actor,
            ActivityEventType eventType,
            String fieldName,
            String oldValue,
            String newValue,
            String commentText,
            Instant createdAt
    ) {
        this(id, taskId, actor, eventType, fieldName, oldValue, newValue, commentText, createdAt, List.of());
    }

    @JsonProperty("actorName")
    public String actorName() {
        return actor != null ? actor.fullName() : null;
    }

    public static TaskActivityLogDto from(TaskActivityLog entry) {
        return from(entry, List.of());
    }

    public static TaskActivityLogDto from(TaskActivityLog entry, List<TaskCommentMentionDto> mentions) {
        return new TaskActivityLogDto(
                entry.getId(),
                entry.getTask().getId(),
                UserSummaryDto.fromUser(entry.getActor()),
                entry.getEventType(),
                entry.getFieldName(),
                entry.getOldValue(),
                entry.getNewValue(),
                entry.getCommentText(),
                entry.getCreatedAt(),
                mentions == null ? List.of() : mentions
        );
    }
}
