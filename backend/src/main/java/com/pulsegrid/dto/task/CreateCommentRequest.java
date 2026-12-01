package com.pulsegrid.dto.task;

import jakarta.validation.constraints.NotBlank;

/**
 * Request payload for {@code POST /api/tasks/{taskId}/comments}.
 */
public record CreateCommentRequest(
        @NotBlank(message = "Comment text is required")
        String commentText
) {
}
