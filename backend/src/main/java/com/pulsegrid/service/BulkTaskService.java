package com.pulsegrid.service;

import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.dto.task.BulkTaskAction;
import com.pulsegrid.dto.task.BulkTaskItemResult;
import com.pulsegrid.dto.task.BulkTaskRequest;
import com.pulsegrid.dto.task.BulkTaskResponse;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates resilient bulk task mutations across isolated per-task transactions.
 */
@Service
@RequiredArgsConstructor
public class BulkTaskService {

    private final BulkTaskItemProcessor bulkTaskItemProcessor;

    public BulkTaskResponse executeBulk(BulkTaskRequest request, UserPrincipal principal) {
        if (principal.getRole() != Role.MANAGER && request.action() != BulkTaskAction.CHANGE_STATUS) {
            throw new AccessDeniedException("Only managers can assign tasks or modify due dates");
        }
        validateRequestParameters(request);

        Set<UUID> uniqueTaskIds = new LinkedHashSet<>(request.taskIds());
        List<BulkTaskItemResult> results = new ArrayList<>(uniqueTaskIds.size());
        int succeededCount = 0;
        int failedCount = 0;

        for (UUID taskId : uniqueTaskIds) {
            try {
                BulkTaskItemResult result = bulkTaskItemProcessor.processTask(taskId, request, principal);
                results.add(result);
                if (result.success()) {
                    succeededCount++;
                } else {
                    failedCount++;
                }
            } catch (BulkItemFailureException ex) {
                failedCount++;
                results.add(new BulkTaskItemResult(taskId, ex.getTaskKey(), false, ex.getMessage()));
            } catch (RuntimeException ex) {
                failedCount++;
                results.add(new BulkTaskItemResult(taskId, null, false, ex.getMessage() != null ? ex.getMessage() : "Unexpected error"));
            }
        }

        return new BulkTaskResponse(uniqueTaskIds.size(), succeededCount, failedCount, results);
    }

    private void validateRequestParameters(BulkTaskRequest request) {
        switch (request.action()) {
            case CHANGE_STATUS -> {
                if (request.status() == null) {
                    throw new DomainRuleException("status is required for CHANGE_STATUS bulk action.");
                }
            }
            case ASSIGN_USER, UNASSIGN_USER -> {
                if (request.userId() == null) {
                    throw new DomainRuleException("userId is required for " + request.action() + " bulk action.");
                }
            }
            case SET_DUE_DATE -> {
                if (request.dueDate() == null) {
                    throw new DomainRuleException("dueDate is required for SET_DUE_DATE bulk action.");
                }
            }
        }
    }
}
