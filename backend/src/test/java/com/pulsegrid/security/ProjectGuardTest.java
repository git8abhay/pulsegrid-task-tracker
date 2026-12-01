package com.pulsegrid.security;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectGuardTest {

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private TaskRepository taskRepository;

    @InjectMocks
    private ProjectGuard projectGuard;

    @Test
    void allowsManagerAccessToAnyProjectAndTask() {
        Authentication auth = authFor(Role.MANAGER, UUID.randomUUID());

        assertThat(projectGuard.canAccessProject(UUID.randomUUID(), auth)).isTrue();
        assertThat(projectGuard.canAccessTask(UUID.randomUUID(), auth)).isTrue();
        verifyNoInteractions(projectMemberRepository, taskRepository);
    }

    @Test
    void allowsMemberOnlyWhenProjectMembershipExists() {
        UUID memberId = UUID.randomUUID();
        UUID allowedProjectId = UUID.randomUUID();
        UUID forbiddenProjectId = UUID.randomUUID();
        Authentication auth = authFor(Role.MEMBER, memberId);

        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(allowedProjectId, memberId)).thenReturn(true);
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(forbiddenProjectId, memberId)).thenReturn(false);

        assertThat(projectGuard.canAccessProject(allowedProjectId, auth)).isTrue();
        assertThat(projectGuard.canAccessProject(forbiddenProjectId, auth)).isFalse();
    }

    @Test
    void allowsMemberTaskAccessOnlyWhenMemberOfOwningProject() {
        UUID memberId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID missingTaskId = UUID.randomUUID();
        Authentication auth = authFor(Role.MEMBER, memberId);

        when(taskRepository.findProjectIdByTaskId(taskId)).thenReturn(Optional.of(projectId));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, memberId)).thenReturn(true);
        when(taskRepository.findProjectIdByTaskId(missingTaskId)).thenReturn(Optional.empty());

        assertThat(projectGuard.canAccessTask(taskId, auth)).isTrue();
        assertThat(projectGuard.canAccessTask(missingTaskId, auth)).isFalse();
    }

    private Authentication authFor(Role role, UUID userId) {
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(userId)
                .email("user@pulsegrid.dev")
                .passwordHash("hash")
                .fullName("Test User")
                .role(role)
                .avatarColor("#4F46E5")
                .build());
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
