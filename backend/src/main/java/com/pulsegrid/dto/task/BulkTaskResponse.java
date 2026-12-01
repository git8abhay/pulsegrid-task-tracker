package com.pulsegrid.dto.task;

import java.util.List;

/**
 * Aggregated summary and per-task results for a bulk task operation.
 */
public record BulkTaskResponse(
        int totalRequested,
        int succeededCount,
        int failedCount,
        List<BulkTaskItemResult> results
) {
}
