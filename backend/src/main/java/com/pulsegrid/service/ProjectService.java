package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.project.CreateProjectRequest;
import com.pulsegrid.dto.project.ProjectDetailDto;
import com.pulsegrid.dto.project.ProjectMemberDto;
import com.pulsegrid.dto.project.ProjectSummaryDto;
import com.pulsegrid.dto.project.UpdateProjectRequest;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.DuplicateResourceException;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Domain service governing project lifecycle, ownership, and project membership cascades.
 */
@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskActivityLogRepository taskActivityLogRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<ProjectSummaryDto> listProjects(UserPrincipal principal, boolean includeArchived) {
        List<Project> projects;
        if (principal.getRole() == Role.MANAGER) {
            projects = includeArchived
                    ? projectRepository.findAllByOrderByUpdatedAtDesc()
                    : projectRepository.findByArchivedFalseOrderByUpdatedAtDesc();
        } else {
            projects = projectRepository.findActiveProjectsByMemberId(principal.getId());
        }

        if (projects.isEmpty()) {
            return Collections.emptyList();
        }

        List<UUID> projectIds = projects.stream().map(Project::getId).toList();
        Map<UUID, Map<TaskStatus, Long>> countsByProject = loadStatusCountsByProject(projectIds);

        return projects.stream()
                .map(project -> {
                    Map<TaskStatus, Long> statusCounts = countsByProject.getOrDefault(project.getId(), emptyStatusMap());
                    long totalTasks = statusCounts.values().stream().mapToLong(Long::longValue).sum();
                    long memberCount = projectMemberRepository.countByIdProjectId(project.getId());
                    return new ProjectSummaryDto(
                            project.getId(),
                            project.getProjectKey(),
                            project.getName(),
                            project.getDescription(),
                            UserSummaryDto.fromUser(project.getOwner()),
                            project.isArchived(),
                            project.getTaskSequence(),
                            memberCount,
                            statusCounts,
                            totalTasks,
                            project.getCreatedAt(),
                            project.getUpdatedAt()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectDetailDto getProject(UUID projectId) {
        Project project = findProjectOrThrow(projectId);
        List<ProjectMemberDto> members = projectMemberRepository.findByProjectIdWithUser(projectId)
                .stream()
                .map(ProjectMemberDto::from)
                .toList();
        Map<TaskStatus, Long> statusCounts = loadStatusCounts(projectId);
        long totalTasks = statusCounts.values().stream().mapToLong(Long::longValue).sum();

        return new ProjectDetailDto(
                project.getId(),
                project.getProjectKey(),
                project.getName(),
                project.getDescription(),
                UserSummaryDto.fromUser(project.getOwner()),
                project.isArchived(),
                project.getTaskSequence(),
                members,
                statusCounts,
                totalTasks,
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    @Transactional
    public ProjectDetailDto createProject(CreateProjectRequest request, UUID actorId) {
        String normalizedKey = request.projectKey().trim().toUpperCase(Locale.ROOT);
        if (projectRepository.existsByProjectKeyIgnoreCase(normalizedKey)) {
            throw new DuplicateResourceException("Project key already exists: " + normalizedKey);
        }

        UUID ownerId = request.ownerId() != null ? request.ownerId() : actorId;
        User owner = findUserOrThrow(ownerId);

        Project project = Project.builder()
                .projectKey(normalizedKey)
                .name(request.name().trim())
                .description(trimToNull(request.description()))
                .owner(owner)
                .archived(false)
                .taskSequence(0)
                .build();
        Project saved = projectRepository.save(project);

        ensureProjectMember(saved, owner);
        return getProject(saved.getId());
    }

    @Transactional
    public ProjectDetailDto updateProject(UUID projectId, UpdateProjectRequest request) {
        Project project = findProjectOrThrow(projectId);
        project.setName(request.name().trim());
        project.setDescription(trimToNull(request.description()));

        if (request.ownerId() != null && !request.ownerId().equals(project.getOwner().getId())) {
            User newOwner = findUserOrThrow(request.ownerId());
            project.setOwner(newOwner);
            ensureProjectMember(project, newOwner);
        }

        projectRepository.save(project);
        return getProject(projectId);
    }

    @Transactional
    public ProjectDetailDto archiveProject(UUID projectId) {
        Project project = findProjectOrThrow(projectId);
        project.setArchived(true);
        projectRepository.save(project);
        return getProject(projectId);
    }

    @Transactional
    public ProjectDetailDto restoreProject(UUID projectId) {
        Project project = findProjectOrThrow(projectId);
        project.setArchived(false);
        projectRepository.save(project);
        return getProject(projectId);
    }

    @Transactional
    public ProjectDetailDto addMember(UUID projectId, UUID userId) {
        Project project = findProjectOrThrow(projectId);
        User user = findUserOrThrow(userId);
        ensureProjectMember(project, user);
        return getProject(projectId);
    }

    @Transactional
    public ProjectDetailDto removeMember(UUID projectId, UUID userId, UUID actorId) {
        Project project = findProjectOrThrow(projectId);
        if (project.getOwner().getId().equals(userId)) {
            throw new DomainRuleException("Cannot remove the project owner from project members; transfer ownership first.");
        }
        if (!projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, userId)) {
            throw new ResourceNotFoundException("User is not a member of project " + project.getProjectKey());
        }

        User removedUser = findUserOrThrow(userId);
        User actor = findUserOrThrow(UserPrincipal.resolveAuthenticatedUserId(actorId));

        List<TaskAssignee> affectedAssignments = taskAssigneeRepository.findByProjectIdAndUserId(projectId, userId);
        for (TaskAssignee assignment : affectedAssignments) {
            taskActivityLogRepository.save(TaskActivityLog.builder()
                    .task(assignment.getTask())
                    .actor(actor)
                    .eventType(ActivityEventType.UNASSIGNED)
                    .fieldName("assignees")
                    .oldValue(removedUser.getFullName())
                    .newValue(null)
                    .build());
        }
        if (!affectedAssignments.isEmpty()) {
            taskAssigneeRepository.deleteAll(affectedAssignments);
        }

        projectMemberRepository.deleteByIdProjectIdAndIdUserId(projectId, userId);
        return getProject(projectId);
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

    private Project findProjectOrThrow(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private User findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private Map<TaskStatus, Long> loadStatusCounts(UUID projectId) {
        Map<TaskStatus, Long> counts = emptyStatusMap();
        for (Object[] row : taskRepository.countStatusByProjectId(projectId)) {
            TaskStatus status = (TaskStatus) row[0];
            Long count = (Long) row[1];
            counts.put(status, count);
        }
        return counts;
    }

    private Map<UUID, Map<TaskStatus, Long>> loadStatusCountsByProject(List<UUID> projectIds) {
        Map<UUID, Map<TaskStatus, Long>> result = new HashMap<>();
        for (UUID projectId : projectIds) {
            result.put(projectId, emptyStatusMap());
        }
        for (Object[] row : taskRepository.countStatusByProjectIds(projectIds)) {
            UUID projectId = (UUID) row[0];
            TaskStatus status = (TaskStatus) row[1];
            Long count = (Long) row[2];
            result.computeIfAbsent(projectId, ignored -> emptyStatusMap()).put(status, count);
        }
        return result;
    }

    private Map<TaskStatus, Long> emptyStatusMap() {
        Map<TaskStatus, Long> map = new EnumMap<>(TaskStatus.class);
        for (TaskStatus status : TaskStatus.values()) {
            map.put(status, 0L);
        }
        return map;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
