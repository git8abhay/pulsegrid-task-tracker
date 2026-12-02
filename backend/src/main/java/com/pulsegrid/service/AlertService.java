package com.pulsegrid.service;

import com.pulsegrid.domain.entity.AlertDismissal;
import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskCommentMention;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.alert.AlertsResponse;
import com.pulsegrid.dto.alert.DismissAlertResponse;
import com.pulsegrid.dto.alert.DismissMentionResponse;
import com.pulsegrid.dto.alert.MentionAlertDto;
import com.pulsegrid.dto.alert.OverdueAlertDto;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Surfaces active overdue task alerts, due-date-bound dismissals, and unread comment @-mentions.
 */
@Service
@RequiredArgsConstructor
public class AlertService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final AlertDismissalRepository alertDismissalRepository;
    private final TaskCommentMentionRepository taskCommentMentionRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public AlertsResponse getAlerts(UserPrincipal principal) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<Project> visibleProjects = principal.getRole() == Role.MANAGER
                ? projectRepository.findByArchivedFalseOrderByUpdatedAtDesc()
                : projectRepository.findActiveProjectsByMemberId(principal.getId());

        List<MentionAlertDto> mentions = loadUnreadMentions(principal, visibleProjects);

        if (visibleProjects.isEmpty()) {
            return new AlertsResponse(List.of(), List.of(), 0, 0, mentions, mentions.size());
        }

        List<UUID> projectIds = visibleProjects.stream().map(Project::getId).toList();
        List<Task> overdueTasks = taskRepository.findOverdueTasksInProjects(projectIds, today, TaskStatus.DONE);
        if (overdueTasks.isEmpty()) {
            return new AlertsResponse(List.of(), List.of(), 0, 0, mentions, mentions.size());
        }

        Map<UUID, LocalDate> dismissedDueDatesByTaskId = new HashMap<>();
        for (AlertDismissal dismissal : alertDismissalRepository.findByUserId(principal.getId())) {
            dismissedDueDatesByTaskId.put(dismissal.getTask().getId(), dismissal.getDismissedForDueDate());
        }

        List<UUID> overdueTaskIds = overdueTasks.stream().map(Task::getId).toList();
        Map<UUID, List<UserSummaryDto>> assigneesByTaskId = new HashMap<>();
        Map<UUID, Set<UUID>> assigneeIdsByTaskId = new HashMap<>();

        for (TaskAssignee ta : taskAssigneeRepository.findByTaskIdInWithUser(overdueTaskIds)) {
            UUID taskId = ta.getTask().getId();
            assigneesByTaskId
                    .computeIfAbsent(taskId, ignored -> new ArrayList<>())
                    .add(UserSummaryDto.fromUser(ta.getUser()));
            assigneeIdsByTaskId
                    .computeIfAbsent(taskId, ignored -> new HashSet<>())
                    .add(ta.getUser().getId());
        }

        List<OverdueAlertDto> myAlerts = new ArrayList<>();
        List<OverdueAlertDto> teamAlerts = new ArrayList<>();
        boolean isManager = principal.getRole() == Role.MANAGER;

        for (Task task : overdueTasks) {
            LocalDate dismissedDueDate = dismissedDueDatesByTaskId.get(task.getId());
            if (dismissedDueDate != null && dismissedDueDate.equals(task.getDueDate())) {
                continue;
            }

            Set<UUID> assigneeIds = assigneeIdsByTaskId.getOrDefault(task.getId(), Collections.emptySet());
            boolean assignedToCurrentUser = assigneeIds.contains(principal.getId());
            if (!assignedToCurrentUser && !isManager) {
                continue;
            }

            OverdueAlertDto dto = toAlertDto(
                    task,
                    today,
                    assignedToCurrentUser,
                    assigneesByTaskId.getOrDefault(task.getId(), List.of())
            );

            if (assignedToCurrentUser) {
                myAlerts.add(dto);
            }
            if (isManager) {
                teamAlerts.add(dto);
            }
        }

        return new AlertsResponse(myAlerts, teamAlerts, myAlerts.size(), teamAlerts.size(), mentions, mentions.size());
    }

    @Transactional(readOnly = true)
    public List<MentionAlertDto> getUnreadMentions(UserPrincipal principal) {
        List<Project> visibleProjects = principal.getRole() == Role.MANAGER
                ? projectRepository.findByArchivedFalseOrderByUpdatedAtDesc()
                : projectRepository.findActiveProjectsByMemberId(principal.getId());
        return loadUnreadMentions(principal, visibleProjects);
    }

    @Transactional
    public DismissMentionResponse dismissMention(UUID mentionId, UUID userId) {
        TaskCommentMention mention = taskCommentMentionRepository.findById(mentionId)
                .orElseThrow(() -> new ResourceNotFoundException("Mention alert not found: " + mentionId));

        if (!mention.getMentionedUser().getId().equals(userId)) {
            throw new AccessDeniedException("You can only dismiss your own mention alerts.");
        }

        mention.setDismissed(true);
        TaskCommentMention saved = taskCommentMentionRepository.save(mention);
        return new DismissMentionResponse(saved.getId(), saved.getTask().getId(), saved.isDismissed());
    }

    @Transactional
    public DismissAlertResponse dismissAlert(UUID taskId, UUID userId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (!taskAssigneeRepository.existsByIdTaskIdAndIdUserId(taskId, userId)) {
            throw new DomainRuleException(
                    "Only users assigned to task " + task.getTaskKey() + " can dismiss its overdue alert."
            );
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (task.getProject().isArchived()
                || task.getDueDate() == null
                || !task.getDueDate().isBefore(today)
                || task.getStatus() == TaskStatus.DONE) {
            throw new DomainRuleException(
                    "Overdue alert can only be dismissed while task " + task.getTaskKey() + " is active and overdue."
            );
        }

        AlertDismissal dismissal = alertDismissalRepository.findByTaskIdAndUserId(taskId, userId)
                .orElseGet(() -> AlertDismissal.builder()
                        .task(task)
                        .user(user)
                        .build());
        dismissal.setDismissedForDueDate(task.getDueDate());
        dismissal.setDismissedAt(Instant.now());

        AlertDismissal saved = alertDismissalRepository.save(dismissal);
        return new DismissAlertResponse(
                task.getId(),
                task.getTaskKey(),
                saved.getDismissedForDueDate(),
                saved.getDismissedAt()
        );
    }

    private List<MentionAlertDto> loadUnreadMentions(UserPrincipal principal, List<Project> visibleProjects) {
        if (visibleProjects.isEmpty()) {
            return List.of();
        }
        Set<UUID> visibleProjectIds = visibleProjects.stream()
                .map(Project::getId)
                .collect(Collectors.toSet());
        return taskCommentMentionRepository.findUnreadByMentionedUserIdWithDetails(principal.getId())
                .stream()
                .filter(m -> !m.getTask().getProject().isArchived()
                        && visibleProjectIds.contains(m.getTask().getProject().getId()))
                .map(this::toMentionAlertDto)
                .toList();
    }

    private MentionAlertDto toMentionAlertDto(TaskCommentMention mention) {
        Task task = mention.getTask();
        Project project = task.getProject();
        User author = mention.getComment().getActor();
        return new MentionAlertDto(
                mention.getId(),
                mention.getComment().getId(),
                task.getId(),
                task.getTaskKey(),
                project.getId(),
                project.getProjectKey(),
                project.getName(),
                task.getTitle(),
                author.getId(),
                author.getFullName(),
                mention.getComment().getCommentText(),
                mention.getCreatedAt()
        );
    }

    private OverdueAlertDto toAlertDto(
            Task task,
            LocalDate today,
            boolean assignedToCurrentUser,
            List<UserSummaryDto> assignees
    ) {
        long daysOverdue = ChronoUnit.DAYS.between(task.getDueDate(), today);
        return new OverdueAlertDto(
                task.getId(),
                task.getTaskKey(),
                task.getProject().getId(),
                task.getProject().getProjectKey(),
                task.getProject().getName(),
                task.getTitle(),
                task.getStatus(),
                task.getPriority(),
                task.getDueDate(),
                daysOverdue,
                assignedToCurrentUser,
                assignees
        );
    }
}
