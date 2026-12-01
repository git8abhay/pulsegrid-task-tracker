package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.dto.task.TaskBlockerDto;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.DuplicateResourceException;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Manages directed blocking dependencies between tasks with DFS cycle detection.
 */
@Service
@RequiredArgsConstructor
public class TaskDependencyService {

    private final TaskRepository taskRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final TaskActivityLogRepository taskActivityLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public List<TaskBlockerDto> addBlocker(UUID taskId, UUID blockingTaskId, UUID actorId) {
        if (taskId.equals(blockingTaskId)) {
            throw new DomainRuleException("A task cannot block itself.");
        }

        Task task = findTaskOrThrow(taskId);
        Task blockingTask = findTaskOrThrow(blockingTaskId);

        if (!task.getProject().getId().equals(blockingTask.getProject().getId())) {
            throw new DomainRuleException("Blocking dependencies can only be created between tasks in the same project.");
        }

        TaskDependencyId dependencyId = new TaskDependencyId(taskId, blockingTaskId);
        if (taskDependencyRepository.existsById(dependencyId)) {
            throw new DuplicateResourceException(
                    task.getTaskKey() + " is already blocked by " + blockingTask.getTaskKey()
            );
        }

        detectCycleOrThrow(task, blockingTask);

        taskDependencyRepository.save(TaskDependency.builder()
                .id(dependencyId)
                .task(task)
                .blockingTask(blockingTask)
                .build());

        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(actorId);
        User actor = userRepository.findById(resolvedActorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + resolvedActorId));
        taskActivityLogRepository.save(TaskActivityLog.builder()
                .task(task)
                .actor(actor)
                .eventType(ActivityEventType.BLOCKER_ADDED)
                .fieldName("blockers")
                .oldValue(null)
                .newValue(blockingTask.getTaskKey())
                .build());

        return getBlockers(taskId);
    }

    @Transactional
    public List<TaskBlockerDto> removeBlocker(UUID taskId, UUID blockingTaskId, UUID actorId) {
        TaskDependencyId dependencyId = new TaskDependencyId(taskId, blockingTaskId);
        TaskDependency existing = taskDependencyRepository.findById(dependencyId)
                .orElseThrow(() -> new ResourceNotFoundException("Blocking dependency does not exist."));

        Task task = existing.getTask();
        String blockerKey = existing.getBlockingTask().getTaskKey();
        taskDependencyRepository.delete(existing);

        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(actorId);
        User actor = userRepository.findById(resolvedActorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + resolvedActorId));
        taskActivityLogRepository.save(TaskActivityLog.builder()
                .task(task)
                .actor(actor)
                .eventType(ActivityEventType.BLOCKER_REMOVED)
                .fieldName("blockers")
                .oldValue(blockerKey)
                .newValue(null)
                .build());

        return getBlockers(taskId);
    }

    @Transactional(readOnly = true)
    public List<TaskBlockerDto> getBlockers(UUID taskId) {
        return taskDependencyRepository.findByTaskIdWithBlockingTask(taskId)
                .stream()
                .map(dep -> TaskBlockerDto.from(dep.getBlockingTask()))
                .toList();
    }

    private void detectCycleOrThrow(Task task, Task blockingTask) {
        List<TaskDependency> projectDependencies = taskDependencyRepository.findByProjectIdWithTasks(task.getProject().getId());
        Map<UUID, List<Task>> blockedByAdjacency = new HashMap<>();
        for (TaskDependency dep : projectDependencies) {
            blockedByAdjacency
                    .computeIfAbsent(dep.getTask().getId(), ignored -> new ArrayList<>())
                    .add(dep.getBlockingTask());
        }

        List<String> cyclePath = new ArrayList<>();
        cyclePath.add(task.getTaskKey());
        Set<UUID> visited = new HashSet<>();

        if (dfsReachesTarget(blockingTask, task.getId(), blockedByAdjacency, visited, cyclePath)) {
            throw new DomainRuleException("Circular dependency rejected: " + String.join(" -> ", cyclePath));
        }
    }

    private boolean dfsReachesTarget(
            Task current,
            UUID targetTaskId,
            Map<UUID, List<Task>> blockedByAdjacency,
            Set<UUID> visited,
            List<String> path
    ) {
        path.add(current.getTaskKey());
        if (current.getId().equals(targetTaskId)) {
            return true;
        }
        if (!visited.add(current.getId())) {
            path.remove(path.size() - 1);
            return false;
        }

        for (Task nextBlocker : blockedByAdjacency.getOrDefault(current.getId(), List.of())) {
            if (dfsReachesTarget(nextBlocker, targetTaskId, blockedByAdjacency, visited, path)) {
                return true;
            }
        }

        path.remove(path.size() - 1);
        return false;
    }

    private Task findTaskOrThrow(UUID taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
    }
}
