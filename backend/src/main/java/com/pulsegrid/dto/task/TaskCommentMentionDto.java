package com.pulsegrid.dto.task;

import com.pulsegrid.domain.entity.TaskCommentMention;

import java.util.UUID;

/**
 * Mentioned project member summary included on task comment responses.
 */
public record TaskCommentMentionDto(
        UUID userId,
        String name
) {
    public static TaskCommentMentionDto from(TaskCommentMention mention) {
        return new TaskCommentMentionDto(
                mention.getMentionedUser().getId(),
                mention.getMentionedUser().getFullName()
        );
    }
}
