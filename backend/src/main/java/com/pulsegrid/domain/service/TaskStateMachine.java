package com.pulsegrid.domain.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.exception.IllegalStateTransitionException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure domain state machine enforcing legal task lifecycle moves, block/unblock restoration,
 * and unfinished-blocker guards before completion.
 */
@Component
public class TaskStateMachine {

    private static final Map<TaskStatus, List<TaskStatus>> STATIC_TRANSITIONS = new EnumMap<>(TaskStatus.class);

    static {
        STATIC_TRANSITIONS.put(TaskStatus.BACKLOG, List.of(TaskStatus.IN_PROGRESS));
        STATIC_TRANSITIONS.put(TaskStatus.IN_PROGRESS, List.of(TaskStatus.IN_REVIEW, TaskStatus.BLOCKED));
        STATIC_TRANSITIONS.put(TaskStatus.IN_REVIEW, List.of(TaskStatus.DONE, TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS));
        STATIC_TRANSITIONS.put(TaskStatus.DONE, List.of(TaskStatus.IN_PROGRESS, TaskStatus.BACKLOG));
    }

    /**
     * Returns the ordered list of target statuses currently legal from {@code task}'s current state,
     * excluding {@code DONE} if any prerequisite blocker is unfinished.
     */
    public List<TaskStatus> getAllowedTransitions(Task task, List<Task> blockingTasks) {
        TaskStatus current = task.getStatus();
        if (current == TaskStatus.BLOCKED) {
            TaskStatus restoreTarget = task.getPreviousStatusBeforeBlock() != null
                    ? task.getPreviousStatusBeforeBlock()
                    : TaskStatus.IN_PROGRESS;
            return List.of(restoreTarget);
        }

        List<TaskStatus> candidates = STATIC_TRANSITIONS.getOrDefault(current, List.of());
        boolean hasUnfinishedBlockers = blockingTasks != null && blockingTasks.stream()
                .anyMatch(blocker -> blocker.getStatus() != TaskStatus.DONE);
        if (hasUnfinishedBlockers) {
            return candidates.stream()
                    .filter(status -> status != TaskStatus.DONE)
                    .toList();
        }
        return candidates;
    }

    /**
     * Convenience helper returning transitions allowed by the task's state without blocker filtering.
     */
    public List<TaskStatus> getAllowedTransitions(Task task) {
        return getAllowedTransitions(task, List.of());
    }

    /**
     * Validates and applies a status transition onto {@code task}, updating
     * {@code previousStatusBeforeBlock} and {@code completedAt} accordingly.
     */
    public void transition(Task task, TaskStatus targetStatus, List<Task> blockingTasks) {
        TaskStatus current = task.getStatus();
        if (current == targetStatus) {
            return;
        }

        List<TaskStatus> baseAllowed = current == TaskStatus.BLOCKED
                ? List.of(task.getPreviousStatusBeforeBlock() != null
                        ? task.getPreviousStatusBeforeBlock()
                        : TaskStatus.IN_PROGRESS)
                : STATIC_TRANSITIONS.getOrDefault(current, List.of());

        if (!baseAllowed.contains(targetStatus)) {
            List<TaskStatus> currentlyAllowed = getAllowedTransitions(task, blockingTasks);
            throw new IllegalStateTransitionException(
                    "Cannot move task " + task.getTaskKey() + " from " + current + " to " + targetStatus
                            + ". Allowed transitions from " + current + ": " + currentlyAllowed
            );
        }

        if (targetStatus == TaskStatus.DONE && blockingTasks != null) {
            List<String> unfinishedKeys = blockingTasks.stream()
                    .filter(blocker -> blocker.getStatus() != TaskStatus.DONE)
                    .map(Task::getTaskKey)
                    .toList();
            if (!unfinishedKeys.isEmpty()) {
                throw new IllegalStateTransitionException(
                        "Cannot move task " + task.getTaskKey() + " to DONE while blocked by unfinished tasks: "
                                + String.join(", ", unfinishedKeys)
                );
            }
        }

        if (targetStatus == TaskStatus.BLOCKED) {
            task.setPreviousStatusBeforeBlock(current);
        } else if (current == TaskStatus.BLOCKED) {
            task.setPreviousStatusBeforeBlock(null);
        }

        if (targetStatus == TaskStatus.DONE) {
            task.setCompletedAt(Instant.now());
        } else if (current == TaskStatus.DONE) {
            task.setCompletedAt(null);
        }

        task.setStatus(targetStatus);
    }
}
