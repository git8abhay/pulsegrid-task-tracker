package com.pulsegrid.service;

import lombok.Getter;

/**
 * Internal unchecked exception thrown inside {@code Propagation.REQUIRES_NEW} bulk item transactions
 * so Spring rolls back the failed item cleanly while preserving its task key and failure reason.
 */
@Getter
class BulkItemFailureException extends RuntimeException {

    private final String taskKey;

    BulkItemFailureException(String taskKey, String message) {
        super(message);
        this.taskKey = taskKey;
    }
}
