package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.domain.service.TaskStateMachine;
import com.pulsegrid.dto.task.BulkTaskItemResult;
import com.pulsegrid.dto.task.BulkTaskRequest;
import com.pulsegrid.exception.IllegalStateTransitionException;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Executes a single bulk task mutation inside its own {@code REQUIRES_NEW} transaction boundary
 * so per-task failures roll back cleanly without affecting sibling tasks.
 */
@Component
@RequiredArgsConstructor
public class BulkTaskItemProcessor {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final TaskStateMachine taskStateMachine;
    private final TaskActivityLogger activityLogger;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BulkTaskItemResult processTask(UUID taskId, BulkTaskRequest request, UserPrincipal principal) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BulkItemFailureException(null, "Task not found: " + taskId));
        String taskKey = task.getTaskKey();

        if (principal.getRole() != Role.MANAGER
                && !projectMemberRepository.existsByIdProjectIdAndIdUserId(task.getProject().getId(), principal.getId())) {
            throw new BulkItemFailureException(
                    taskKey,
                    "Access denied: not a member of project " + task.getProject().getProjectKey()
            );
        }

        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(principal.getId());
        User actor = userRepository.findById(resolvedActorId)
                .orElseThrow(() -> new BulkItemFailureException(taskKey, "Authenticated user not found"));

        switch (request.action()) {
            case CHANGE_STATUS -> applyStatusChange(task, request.status(), actor);
            case ASSIGN_USER -> applyAssignUser(task, request.userId(), actor);
            case UNASSIGN_USER -> applyUnassignUser(task, request.userId(), actor);
            case SET_DUE_DATE -> applySetDueDate(task, request.dueDate(), actor);
        }

        return new BulkTaskItemResult(taskId, taskKey, true, "Updated successfully");
    }

    private void applyStatusChange(Task task, TaskStatus targetStatus, User actor) {
        TaskStatus previousStatus = task.getStatus();
        if (previousStatus == targetStatus) {
            return;
        }
        List<Task> blockingTasks = taskDependencyRepository.findByTaskIdWithBlockingTask(task.getId())
                .stream()
                .map(TaskDependency::getBlockingTask)
                .toList();
        try {
            taskStateMachine.transition(task, targetStatus, blockingTasks);
        } catch (IllegalStateTransitionException ex) {
            throw new BulkItemFailureException(task.getTaskKey(), ex.getMessage());
        }
        activityLogger.logStatusChange(task, actor, previousStatus.name(), task.getStatus().name());
        taskRepository.save(task);
    }

    private void applyAssignUser(Task task, UUID userId, User actor) {
        User targetUser = userRepository.findById(userId)
                .orElseThrow(() -> new BulkItemFailureException(task.getTaskKey(), "Target user not found: " + userId));

        if (targetUser.getRole() != Role.MANAGER
                && !projectMemberRepository.existsByIdProjectIdAndIdUserId(task.getProject().getId(), targetUser.getId())) {
            throw new BulkItemFailureException(
                    task.getTaskKey(),
                    "User " + targetUser.getFullName() + " is not a member of project " + task.getProject().getProjectKey()
            );
        }

        if (!taskAssigneeRepository.existsByIdTaskIdAndIdUserId(task.getId(), targetUser.getId())) {
            taskAssigneeRepository.save(TaskAssignee.builder()
                    .id(new TaskAssigneeId(task.getId(), targetUser.getId()))
                    .task(task)
                    .user(targetUser)
                    .build());
            activityLogger.logAssigned(task, actor, targetUser);
        }
    }

    private void applyUnassignUser(Task task, UUID userId, User actor) {
        User targetUser = userRepository.findById(userId)
                .orElseThrow(() -> new BulkItemFailureException(task.getTaskKey(), "Target user not found: " + userId));

        TaskAssigneeId assigneeId = new TaskAssigneeId(task.getId(), targetUser.getId());
        taskAssigneeRepository.findById(assigneeId).ifPresent(existing -> {
            taskAssigneeRepository.delete(existing);
            activityLogger.logUnassigned(task, actor, targetUser);
        });
    }

    private void applySetDueDate(Task task, java.time.LocalDate dueDate, User actor) {
        String oldVal = task.getDueDate() != null ? task.getDueDate().toString() : null;
        String newVal = dueDate != null ? dueDate.toString() : null;
        activityLogger.logFieldChangeIfDifferent(task, actor, "dueDate", oldVal, newVal);
        task.setDueDate(dueDate);
        taskRepository.save(task);
    }
}
