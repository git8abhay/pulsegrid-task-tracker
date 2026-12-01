package com.pulsegrid.security;

import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Authorization guard bean invoked via {@code @PreAuthorize("@projectGuard...")}
 * to ensure {@code MEMBER} users can only access projects and tasks they belong to.
 */
@Component("projectGuard")
@RequiredArgsConstructor
public class ProjectGuard {

    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;

    @Transactional(readOnly = true)
    public boolean canAccessProject(UUID projectId, Authentication authentication) {
        UserPrincipal principal = extractPrincipal(authentication);
        if (principal == null || projectId == null) {
            return false;
        }
        if (principal.getRole() == Role.MANAGER) {
            return true;
        }
        return projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, principal.getId());
    }

    @Transactional(readOnly = true)
    public boolean canAccessTask(UUID taskId, Authentication authentication) {
        UserPrincipal principal = extractPrincipal(authentication);
        if (principal == null || taskId == null) {
            return false;
        }
        if (principal.getRole() == Role.MANAGER) {
            return true;
        }
        return taskRepository.findProjectIdByTaskId(taskId)
                .map(projectId -> projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, principal.getId()))
                .orElse(false);
    }

    private UserPrincipal extractPrincipal(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        if (authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        return null;
    }
}
