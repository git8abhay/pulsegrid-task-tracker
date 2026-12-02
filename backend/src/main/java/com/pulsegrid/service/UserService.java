package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.user.CreateUserRequest;
import com.pulsegrid.dto.user.CreateUserResponse;
import com.pulsegrid.dto.user.TeamMemberOverviewDto;
import com.pulsegrid.dto.user.UpdateUserRequest;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.DuplicateResourceException;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.TaskTimeEntryRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Directory and manager-driven lifecycle service for platform user accounts and project roster sync.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private static final String[] AVATAR_PALETTE = {
            "#4F46E5", "#0D9488", "#E11D48", "#D97706", "#2563EB", "#7C3AED", "#059669", "#B45309"
    };

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskActivityLogRepository taskActivityLogRepository;
    private final TaskCommentMentionRepository taskCommentMentionRepository;
    private final TaskTimeEntryRepository taskTimeEntryRepository;
    private final AlertDismissalRepository alertDismissalRepository;
    private final PasswordEncoder passwordEncoder;
    private final WelcomeEmailService welcomeEmailService;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<UserSummaryDto> listUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "fullName"))
                .stream()
                .map(UserSummaryDto::fromUser)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TeamMemberOverviewDto> listTeamOverview() {
        List<User> users = userRepository.findAll(Sort.by(Sort.Direction.ASC, "fullName"));
        List<Project> activeProjects = projectRepository.findByArchivedFalseOrderByUpdatedAtDesc();
        List<UUID> activeProjectIds = activeProjects.stream().map(Project::getId).toList();

        Map<UUID, Set<String>> projectKeysByUser = new HashMap<>();
        Map<UUID, Long> activeTasksByUser = new HashMap<>();

        if (!activeProjectIds.isEmpty()) {
            for (ProjectMember pm : projectMemberRepository.findByProjectIdInWithUser(activeProjectIds)) {
                projectKeysByUser
                        .computeIfAbsent(pm.getUser().getId(), ignored -> new LinkedHashSet<>())
                        .add(pm.getProject().getProjectKey());
            }

            List<Task> activeTasks = taskRepository.findActiveTasksByProjectIds(activeProjectIds);
            List<UUID> openTaskIds = activeTasks.stream()
                    .filter(t -> t.getStatus() != TaskStatus.DONE)
                    .map(Task::getId)
                    .toList();

            if (!openTaskIds.isEmpty()) {
                for (TaskAssignee ta : taskAssigneeRepository.findByTaskIdInWithUser(openTaskIds)) {
                    activeTasksByUser.merge(ta.getUser().getId(), 1L, Long::sum);
                }
            }
        }

        return users.stream()
                .map(user -> toOverviewDto(user, projectKeysByUser, activeTasksByUser))
                .toList();
    }

    @Transactional
    public CreateUserResponse createUser(CreateUserRequest request, UUID actorId) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with email " + normalizedEmail + " already exists.");
        }

        String trimmedName = request.name().trim();
        User saved = userRepository.save(User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(trimmedName)
                .role(request.role())
                .avatarColor(pickAvatarColor(normalizedEmail))
                .build());

        List<String> assignedProjectKeys = new ArrayList<>();
        if (request.projectIds() != null && !request.projectIds().isEmpty()) {
            Set<UUID> uniqueProjectIds = new LinkedHashSet<>(request.projectIds());
            for (UUID projectId : uniqueProjectIds) {
                Project project = findProjectOrThrow(projectId);
                ensureProjectMember(project, saved);
                assignedProjectKeys.add(project.getProjectKey());
            }
            assignedProjectKeys.sort(String::compareTo);
        }

        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(actorId);
        String invitedByName = resolvedActorId != null
                ? userRepository.findById(resolvedActorId).map(User::getFullName).orElse("Workspace Manager")
                : "Workspace Manager";

        WelcomeEmailService.WelcomeEmailResult emailResult =
                welcomeEmailService.sendWelcomeEmail(saved, request.password(), invitedByName);

        return new CreateUserResponse(
                saved.getId(),
                saved.getFullName(),
                saved.getEmail(),
                saved.getRole(),
                emailResult.emailSent(),
                emailResult.message(),
                assignedProjectKeys
        );
    }

    @Transactional
    public TeamMemberOverviewDto updateUser(UUID userId, UpdateUserRequest request, UUID actorId) {
        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(actorId);
        User targetUser = findUserOrThrow(userId);
        User actor = resolvedActorId != null ? findUserOrThrow(resolvedActorId) : targetUser;

        if (userId.equals(resolvedActorId) && request.role() != Role.MANAGER) {
            throw new DomainRuleException("Cannot demote your own manager account.");
        }

        targetUser.setFullName(request.name().trim());
        targetUser.setRole(request.role());
        userRepository.save(targetUser);

        if (request.projectIds() != null) {
            syncUserProjects(targetUser, request.projectIds(), actor);
        }

        return listTeamOverview().stream()
                .filter(dto -> dto.id().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    @Transactional
    public void deleteUser(UUID userId, UUID actorId) {
        UUID resolvedActorId = UserPrincipal.resolveAuthenticatedUserId(actorId);
        if (userId.equals(resolvedActorId)) {
            throw new DomainRuleException("Cannot delete your own manager account");
        }

        User targetUser = findUserOrThrow(userId);
        User actor = resolvedActorId != null
                ? findUserOrThrow(resolvedActorId)
                : throwMissingActor();

        // Transfer ownership of any projects owned by the removed user to the acting manager
        for (Project ownedProject : projectRepository.findByOwnerId(userId)) {
            ownedProject.setOwner(actor);
            projectRepository.save(ownedProject);
            ensureProjectMember(ownedProject, actor);
        }

        // Unassign from all tasks and append UNASSIGNED audit logs attributed to the acting manager
        List<TaskAssignee> assignments = taskAssigneeRepository.findByIdUserIdWithTask(userId);
        for (TaskAssignee assignment : assignments) {
            taskActivityLogRepository.save(TaskActivityLog.builder()
                    .task(assignment.getTask())
                    .actor(actor)
                    .eventType(ActivityEventType.UNASSIGNED)
                    .fieldName("assignees")
                    .oldValue(targetUser.getFullName())
                    .newValue(null)
                    .build());
        }
        if (!assignments.isEmpty()) {
            taskAssigneeRepository.deleteAll(assignments);
        }

        projectMemberRepository.deleteByIdUserId(userId);
        alertDismissalRepository.deleteByUserId(userId);
        taskCommentMentionRepository.deleteByMentionedUserId(userId);
        taskTimeEntryRepository.deleteByUserId(userId);

        // Preserve immutable audit trail by re-attributing actor FK to the acting manager before deletion
        entityManager.createQuery("update TaskActivityLog l set l.actor = :actor where l.actor.id = :userId")
                .setParameter("actor", actor)
                .setParameter("userId", userId)
                .executeUpdate();

        entityManager.flush();
        userRepository.delete(targetUser);
    }

    private void syncUserProjects(User targetUser, List<UUID> requestedProjectIds, User actor) {
        Set<UUID> desiredProjectIds = new LinkedHashSet<>(requestedProjectIds);
        Map<UUID, Project> desiredProjectsById = new HashMap<>();
        for (UUID projectId : desiredProjectIds) {
            desiredProjectsById.put(projectId, findProjectOrThrow(projectId));
        }

        List<ProjectMember> currentMemberships = projectMemberRepository.findByIdUserId(targetUser.getId());
        Set<UUID> currentProjectIds = currentMemberships.stream()
                .map(pm -> pm.getId().getProjectId())
                .collect(Collectors.toSet());

        // Add newly selected memberships
        for (UUID desiredId : desiredProjectIds) {
            if (!currentProjectIds.contains(desiredId)) {
                ensureProjectMember(desiredProjectsById.get(desiredId), targetUser);
            }
        }

        // Remove deselected memberships and cascade unassignments on their tasks
        for (ProjectMember membership : currentMemberships) {
            UUID existingProjectId = membership.getId().getProjectId();
            if (desiredProjectIds.contains(existingProjectId)) {
                continue;
            }
            Project project = findProjectOrThrow(existingProjectId);
            if (project.isArchived()) {
                continue;
            }
            if (project.getOwner().getId().equals(targetUser.getId())) {
                if (targetUser.getId().equals(actor.getId())) {
                    throw new DomainRuleException(
                            "Cannot remove the project owner from project " + project.getProjectKey()
                                    + "; transfer ownership first."
                    );
                }
                project.setOwner(actor);
                projectRepository.save(project);
                ensureProjectMember(project, actor);
            }

            List<TaskAssignee> affectedAssignments =
                    taskAssigneeRepository.findByProjectIdAndUserId(existingProjectId, targetUser.getId());
            for (TaskAssignee assignment : affectedAssignments) {
                taskActivityLogRepository.save(TaskActivityLog.builder()
                        .task(assignment.getTask())
                        .actor(actor)
                        .eventType(ActivityEventType.UNASSIGNED)
                        .fieldName("assignees")
                        .oldValue(targetUser.getFullName())
                        .newValue(null)
                        .build());
            }
            if (!affectedAssignments.isEmpty()) {
                taskAssigneeRepository.deleteAll(affectedAssignments);
            }

            projectMemberRepository.deleteByIdProjectIdAndIdUserId(existingProjectId, targetUser.getId());
        }
    }

    private TeamMemberOverviewDto toOverviewDto(
            User user,
            Map<UUID, Set<String>> projectKeysByUser,
            Map<UUID, Long> activeTasksByUser
    ) {
        List<String> keys = new ArrayList<>(projectKeysByUser.getOrDefault(user.getId(), Set.of()));
        keys.sort(String::compareTo);
        return new TeamMemberOverviewDto(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getAvatarColor(),
                user.getCreatedAt(),
                keys,
                keys.size(),
                activeTasksByUser.getOrDefault(user.getId(), 0L)
        );
    }

    private void ensureProjectMember(Project project, User user) {
        if (!projectMemberRepository.existsByIdProjectIdAndIdUserId(project.getId(), user.getId())) {
            projectMemberRepository.save(ProjectMember.builder()
                    .id(new ProjectMemberId(project.getId(), user.getId()))
                    .project(project)
                    .user(user)
                    .build());
        }
    }

    private User findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private Project findProjectOrThrow(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private User throwMissingActor() {
        throw new DomainRuleException("Authenticated manager context is required.");
    }

    private String pickAvatarColor(String email) {
        int index = Math.floorMod(email.hashCode(), AVATAR_PALETTE.length);
        return AVATAR_PALETTE[index];
    }
}
