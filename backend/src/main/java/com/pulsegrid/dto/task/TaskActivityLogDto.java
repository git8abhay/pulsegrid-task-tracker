package com.pulsegrid.dto.task;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.dto.auth.UserSummaryDto;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable timeline entry representation returned by {@code GET /api/tasks/{taskId}/timeline}.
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
        Instant createdAt
) {
    @JsonProperty("actorName")
    public String actorName() {
        return actor != null ? actor.fullName() : null;
    }

    public static TaskActivityLogDto from(TaskActivityLog entry) {
        return new TaskActivityLogDto(
                entry.getId(),
                entry.getTask().getId(),
                UserSummaryDto.fromUser(entry.getActor()),
                entry.getEventType(),
                entry.getFieldName(),
                entry.getOldValue(),
                entry.getNewValue(),
                entry.getCommentText(),
                entry.getCreatedAt()
        );
    }
}
