package com.pulsegrid.exception;

import java.time.Instant;
import java.util.Map;

/**
 * Standard JSON error payload returned across validation, domain, and security failures.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors
) {
}
