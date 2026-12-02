package com.pulsegrid.dto.task;

import com.pulsegrid.domain.entity.TaskTimeEntry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Single logged time entry representation.
 */
public record TaskTimeEntryDto(
        UUID id,
        UUID userId,
        String userName,
        BigDecimal hours,
        String note,
        Instant loggedAt
) {
    public static TaskTimeEntryDto from(TaskTimeEntry entry) {
        return new TaskTimeEntryDto(
                entry.getId(),
                entry.getUser().getId(),
                entry.getUser().getFullName(),
                normalizeHours(entry.getHours()),
                entry.getNote(),
                entry.getLoggedAt()
        );
    }

    public static BigDecimal normalizeHours(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
