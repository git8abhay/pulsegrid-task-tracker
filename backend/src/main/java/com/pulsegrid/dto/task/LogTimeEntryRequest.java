package com.pulsegrid.dto.task;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request payload for logging time against a task.
 */
public record LogTimeEntryRequest(
        @NotNull(message = "Hours is required")
        @DecimalMin(value = "0", inclusive = false, message = "Hours must be greater than 0")
        @DecimalMax(value = "24", inclusive = true, message = "Hours must be at most 24")
        BigDecimal hours,

        @Size(max = 1000, message = "Note cannot exceed 1000 characters")
        String note
) {
}
