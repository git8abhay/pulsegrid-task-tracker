package com.pulsegrid.dto.alert;

import java.util.UUID;

/**
 * Confirmation payload returned when a user dismisses an @-mention alert.
 */
public record DismissMentionResponse(
        UUID mentionId,
        UUID taskId,
        boolean dismissed
) {
}
