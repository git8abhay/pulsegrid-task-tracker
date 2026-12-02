package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.TaskCommentMention;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskTimeEntry;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.domain.service.TaskStateMachine;
import com.pulsegrid.dto.task.CreateTaskRequest;
import com.pulsegrid.dto.task.CreateTimeEntryResponse;
import com.pulsegrid.dto.task.LogTimeEntryRequest;
import com.pulsegrid.dto.task.TaskActivityLogDto;
import com.pulsegrid.dto.task.TaskCommentMentionDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.TaskTimeEntriesResponse;
import com.pulsegrid.dto.task.TaskTimeEntryDto;
import com.pulsegrid.dto.task.UpdateTaskRequest;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.TaskTimeEntryRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Orchestrates task creation, validated updates, member-scoped assignments, deletion,
 * and immutable timeline comments.
 */
@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final TaskActivityLogRepository taskActivityLogRepository;
    private final TaskCommentMentionRepository taskCommentMentionRepository;
    private final TaskTimeEntryRepository taskTimeEntryRepository;
    private final AlertDismissalRepository alertDismissalRepository;
    private final UserRepository userRepository;
    private final TaskStateMachine taskStateMachine;
    private final TaskActivityLogger activityLogger;
    private final TaskDtoMapper taskDtoMapper;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<TaskDto> listTasksByProject(UUID projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        return taskDtoMapper.toDtos(taskRepository.findByProjectId(projectId));
    }

    @Transactional(readOnly = true)
    public TaskDto getTask(UUID taskId) {
        return taskDtoMapper.toDto(findTaskOrThrow(taskId));
    }

    @Transactional
    public TaskDto createTask(UUID projectId, CreateTaskRequest request, UUID actorId) {
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        User actor = resolveAuthenticatedActor(actorId);

        String taskKey = project.allocateNextTaskKey();
        projectRepository.save(project);

        Task task = Task.builder()
                .taskKey(taskKey)
                .project(project)
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .status(TaskStatus.BACKLOG)
                .priority(request.priority())
                .dueDate(request.dueDate())
                .build();
        Task saved = taskRepository.save(task);
        activityLogger.logCreated(saved, actor);

        if (request.assigneeIds() != null && !request.assigneeIds().isEmpty()) {
            List<User> assignees = validateAndLoadProjectMembers(project.getId(), request.assigneeIds());
            for (User assignee : assignees) {
                taskAssigneeRepository.save(TaskAssignee.builder()
                        .id(new TaskAssigneeId(saved.getId(), assignee.getId()))
                        .task(saved)
                        .user(assignee)
                        .build());
                activityLogger.logAssigned(saved, actor, assignee);
            }
        }

        return taskDtoMapper.toDto(saved);
    }

    @Transactional
    public TaskDto updateTask(UUID taskId, UpdateTaskRequest request, UUID actorId) {
        Task task = findTaskOrThrow(taskId);
        User actor = resolveAuthenticatedActor(actorId);

        String newTitle = request.title().trim();
        String newDesc = trimToNull(request.description());
        LocalDate newDueDate = request.dueDate();

        boolean dueDateChanged = !Objects.equals(task.getDueDate(), newDueDate);
        List<TaskAssignee> currentAssignments = null;
        boolean assigneesChanged = false;
        if (request.assigneeIds() != null) {
            currentAssignments = taskAssigneeRepository.findByTaskIdWithUser(task.getId());
            Set<UUID> requestedIds = new LinkedHashSet<>(request.assigneeIds());
            Set<UUID> currentIds = currentAssignments.stream()
                    .map(ta -> ta.getUser().getId())
                    .collect(Collectors.toSet());
            assigneesChanged = !requestedIds.equals(currentIds);
        }

        if ((dueDateChanged || assigneesChanged) && actor.getRole() != Role.MANAGER) {
            throw new AccessDeniedException("Only managers can assign tasks or modify due dates");
        }

        activityLogger.logFieldChangeIfDifferent(task, actor, "title", task.getTitle(), newTitle);
        activityLogger.logFieldChangeIfDifferent(task, actor, "description", task.getDescription(), newDesc);
        activityLogger.logFieldChangeIfDifferent(
                task, actor, "priority", task.getPriority().name(), request.priority().name()
        );
        activityLogger.logFieldChangeIfDifferent(
                task,
                actor,
                "dueDate",
                task.getDueDate() != null ? task.getDueDate().toString() : null,
                newDueDate != null ? newDueDate.toString() : null
        );

        task.setTitle(newTitle);
        task.setDescription(newDesc);
        task.setPriority(request.priority());
        task.setDueDate(newDueDate);

        if (request.status() != task.getStatus()) {
            TaskStatus previousStatus = task.getStatus();
            List<Task> blockingTasks = taskDependencyRepository.findByTaskIdWithBlockingTask(taskId)
                    .stream()
                    .map(TaskDependency::getBlockingTask)
                    .toList();
            taskStateMachine.transition(task, request.status(), blockingTasks);
            activityLogger.logStatusChange(task, actor, previousStatus.name(), task.getStatus().name());
        }

        if (assigneesChanged) {
            syncAssignees(task, request.assigneeIds(), currentAssignments, actor);
        }

        Task saved = taskRepository.save(task);
        return taskDtoMapper.toDto(saved);
    }

    @Transactional
    public void deleteTask(UUID taskId) {
        Task task = findTaskOrThrow(taskId);
        taskDependencyRepository.deleteAllForTask(taskId);
        taskAssigneeRepository.deleteByIdTaskId(taskId);
        alertDismissalRepository.deleteByTaskId(taskId);
        taskCommentMentionRepository.deleteByTaskId(taskId);
        taskTimeEntryRepository.deleteByTaskId(taskId);
        entityManager.createQuery("delete from TaskActivityLog l where l.task.id = :taskId")
                .setParameter("taskId", taskId)
                .executeUpdate();
        taskRepository.delete(task);
    }

    @Transactional(readOnly = true)
    public List<TaskActivityLogDto> getTimeline(UUID taskId) {
        findTaskOrThrow(taskId);
        Map<UUID, List<TaskCommentMentionDto>> mentionsByCommentId = taskCommentMentionRepository
                .findByTaskIdWithMentionedUser(taskId)
                .stream()
                .collect(Collectors.groupingBy(
                        m -> m.getComment().getId(),
                        Collectors.mapping(TaskCommentMentionDto::from, Collectors.toList())
                ));
        return taskActivityLogRepository.findByTaskIdOrderByCreatedAtAsc(taskId)
                .stream()
                .map(entry -> entry.getEventType() == ActivityEventType.COMMENT
                        ? TaskActivityLogDto.from(entry, mentionsByCommentId.getOrDefault(entry.getId(), List.of()))
                        : TaskActivityLogDto.from(entry))
                .toList();
    }

    @Transactional
    public TaskActivityLogDto addComment(UUID taskId, String commentText, UUID actorId) {
        Task task = findTaskOrThrow(taskId);
        User actor = resolveAuthenticatedActor(actorId);
        String trimmedComment = commentText.trim();
        TaskActivityLog entry = activityLogger.logComment(task, actor, trimmedComment);

        List<TaskCommentMentionDto> mentionDtos = List.of();
        if (task.getProject() != null && !task.getProject().isArchived()) {
            List<User> projectMembers = projectMemberRepository.findByProjectIdWithUser(task.getProject().getId())
                    .stream()
                    .map(pm -> pm.getUser())
                    .toList();
            List<User> mentionedUsers = CommentMentionParser.extractMentionedUsers(
                    trimmedComment,
                    projectMembers,
                    actor.getId()
            );
            if (!mentionedUsers.isEmpty()) {
                List<TaskCommentMention> mentions = mentionedUsers.stream()
                        .map(mentionedUser -> TaskCommentMention.builder()
                                .comment(entry)
                                .task(task)
                                .mentionedUser(mentionedUser)
                                .dismissed(false)
                                .build())
                        .toList();
                List<TaskCommentMention> savedMentions = taskCommentMentionRepository.saveAll(mentions);
                mentionDtos = savedMentions.stream().map(TaskCommentMentionDto::from).toList();
            }
        }

        return TaskActivityLogDto.from(entry, mentionDtos);
    }

    @Transactional(readOnly = true)
    public TaskTimeEntriesResponse getTimeEntries(UUID taskId) {
        findTaskOrThrow(taskId);
        List<TaskTimeEntryDto> entries = taskTimeEntryRepository.findByTaskIdWithUserOrderByLoggedAtAsc(taskId)
                .stream()
                .map(TaskTimeEntryDto::from)
                .toList();
        BigDecimal totalHours = TaskTimeEntryDto.normalizeHours(taskTimeEntryRepository.sumHoursByTaskId(taskId));
        return new TaskTimeEntriesResponse(entries, totalHours);
    }

    @Transactional
    public CreateTimeEntryResponse logTimeEntry(UUID taskId, LogTimeEntryRequest request, UUID actorId) {
        Task task = findTaskOrThrow(taskId);
        User actor = resolveAuthenticatedActor(actorId);
        if (request.hours() == null
                || request.hours().compareTo(BigDecimal.ZERO) <= 0
                || request.hours().compareTo(BigDecimal.valueOf(24)) > 0) {
            throw new DomainRuleException("Hours must be greater than 0 and at most 24.");
        }

        BigDecimal scaledHours = request.hours().setScale(2, RoundingMode.HALF_UP);
        TaskTimeEntry saved = taskTimeEntryRepository.save(TaskTimeEntry.builder()
                .task(task)
                .user(actor)
                .hours(scaledHours)
                .note(trimToNull(request.note()))
                .build());

        activityLogger.logTimeLogged(task, actor, scaledHours);

        BigDecimal totalHours = TaskTimeEntryDto.normalizeHours(taskTimeEntryRepository.sumHoursByTaskId(taskId));
        return new CreateTimeEntryResponse(TaskTimeEntryDto.from(saved), totalHours);
    }

    private void syncAssignees(
            Task task,
            Collection<UUID> requestedIds,
            List<TaskAssignee> currentAssignments,
            User actor
    ) {
        List<User> desiredUsers = validateAndLoadProjectMembers(task.getProject().getId(), requestedIds);
        Set<UUID> desiredIds = desiredUsers.stream().map(User::getId).collect(Collectors.toCollection(LinkedHashSet::new));

        Map<UUID, TaskAssignee> currentByUserId = currentAssignments.stream()
                .collect(Collectors.toMap(ta -> ta.getUser().getId(), Function.identity()));

        for (TaskAssignee existing : currentAssignments) {
            if (!desiredIds.contains(existing.getUser().getId())) {
                taskAssigneeRepository.delete(existing);
                activityLogger.logUnassigned(task, actor, existing.getUser());
            }
        }

        for (User candidate : desiredUsers) {
            if (!currentByUserId.containsKey(candidate.getId())) {
                taskAssigneeRepository.save(TaskAssignee.builder()
                        .id(new TaskAssigneeId(task.getId(), candidate.getId()))
                        .task(task)
                        .user(candidate)
                        .build());
                activityLogger.logAssigned(task, actor, candidate);
            }
        }
    }

    private User resolveAuthenticatedActor(UUID fallbackActorId) {
        UUID resolvedId = UserPrincipal.resolveAuthenticatedUserId(fallbackActorId);
        return findUserOrThrow(resolvedId);
    }

    private List<User> validateAndLoadProjectMembers(UUID projectId, Collection<UUID> candidateIds) {
        Set<UUID> uniqueIds = new LinkedHashSet<>(candidateIds);
        return uniqueIds.stream().map(userId -> {
            User user = findUserOrThrow(userId);
            if (user.getRole() != Role.MANAGER
                    && !projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, userId)) {
                throw new DomainRuleException(
                        "User " + user.getFullName() + " cannot be assigned because they are not a member of this project."
                );
            }
            return user;
        }).toList();
    }

    private Task findTaskOrThrow(UUID taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
    }

    private User findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
