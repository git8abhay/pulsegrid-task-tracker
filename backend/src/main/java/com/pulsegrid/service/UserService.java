package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.user.CreateUserRequest;
import com.pulsegrid.dto.user.CreateUserResponse;
import com.pulsegrid.dto.user.TeamMemberOverviewDto;
import com.pulsegrid.exception.DuplicateResourceException;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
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

/**
 * Directory and manager-driven onboarding service for platform user accounts.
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
    private final PasswordEncoder passwordEncoder;
    private final WelcomeEmailService welcomeEmailService;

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

        return users.stream().map(user -> {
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
        }).toList();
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
                emailResult.message()
        );
    }

    private String pickAvatarColor(String email) {
        int index = Math.floorMod(email.hashCode(), AVATAR_PALETTE.length);
        return AVATAR_PALETTE[index];
    }
}
