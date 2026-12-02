package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.domain.service.TaskStateMachine;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.task.TaskBlockerDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.TaskTimeEntryDto;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskTimeEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Hydrates {@link Task} entities into {@link TaskDto} payloads using batched assignee, blocker,
 * and logged-hours lookups.
 */
@Component
@RequiredArgsConstructor
public class TaskDtoMapper {

    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final TaskTimeEntryRepository taskTimeEntryRepository;
    private final TaskStateMachine taskStateMachine;

    public TaskDto toDto(Task task) {
        return toDtos(List.of(task)).getFirst();
    }

    public List<TaskDto> toDtos(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return Collections.emptyList();
        }
        List<UUID> taskIds = tasks.stream().map(Task::getId).toList();

        Map<UUID, List<UserSummaryDto>> assigneesByTask = taskAssigneeRepository.findByTaskIdInWithUser(taskIds)
                .stream()
                .collect(Collectors.groupingBy(
                        ta -> ta.getTask().getId(),
                        Collectors.mapping(ta -> UserSummaryDto.fromUser(ta.getUser()), Collectors.toList())
                ));

        Map<UUID, List<Task>> blockingTasksByTask = taskDependencyRepository.findByTaskIdInWithBlockingTask(taskIds)
                .stream()
                .collect(Collectors.groupingBy(
                        td -> td.getTask().getId(),
                        Collectors.mapping(TaskDependency::getBlockingTask, Collectors.toList())
                ));

        Map<UUID, BigDecimal> loggedHoursByTask = new HashMap<>();
        for (Object[] row : taskTimeEntryRepository.sumHoursByTaskIds(taskIds)) {
            UUID id = (UUID) row[0];
            BigDecimal sum = (BigDecimal) row[1];
            loggedHoursByTask.put(id, TaskTimeEntryDto.normalizeHours(sum));
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        return tasks.stream().map(task -> {
            List<Task> blockingTasks = blockingTasksByTask.getOrDefault(task.getId(), List.of());
            List<TaskBlockerDto> blockerDtos = blockingTasks.stream().map(TaskBlockerDto::from).toList();
            List<UserSummaryDto> assigneeDtos = assigneesByTask.getOrDefault(task.getId(), List.of());
            boolean overdue = task.getDueDate() != null
                    && task.getDueDate().isBefore(today)
                    && task.getStatus() != TaskStatus.DONE;

            return new TaskDto(
                    task.getId(),
                    task.getTaskKey(),
                    task.getProject().getId(),
                    task.getProject().getProjectKey(),
                    task.getProject().getName(),
                    task.getTitle(),
                    task.getDescription(),
                    task.getStatus(),
                    task.getPreviousStatusBeforeBlock(),
                    task.getPriority(),
                    task.getDueDate(),
                    overdue,
                    assigneeDtos,
                    blockerDtos,
                    taskStateMachine.getAllowedTransitions(task, blockingTasks),
                    task.getCreatedAt(),
                    task.getUpdatedAt(),
                    task.getCompletedAt(),
                    loggedHoursByTask.getOrDefault(task.getId(), BigDecimal.ZERO)
            );
        }).toList();
    }
}
