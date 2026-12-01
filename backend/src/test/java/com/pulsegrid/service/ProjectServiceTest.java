package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskAssigneeRepository taskAssigneeRepository;
    @Mock
    private TaskActivityLogRepository taskActivityLogRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ProjectService projectService;

    @Test
    void removeMemberCascadesUnassignmentAndLogsUnassignedActivityPerTask() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID managerId = UUID.randomUUID();

        User owner = User.builder().id(ownerId).email("owner@pg.dev").fullName("Owner").role(Role.MANAGER).avatarColor("#111111").build();
        User member = User.builder().id(memberId).email("member@pg.dev").fullName("Sam Member").role(Role.MEMBER).avatarColor("#222222").build();
        User manager = User.builder().id(managerId).email("mgr@pg.dev").fullName("Mgr").role(Role.MANAGER).avatarColor("#333333").build();
        Project project = Project.builder().id(projectId).projectKey("FIN").name("Fin").owner(owner).build();

        Task t1 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-1").project(project).title("T1").build();
        Task t2 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-2").project(project).title("T2").build();
        List<TaskAssignee> assignments = List.of(
                TaskAssignee.builder().id(new TaskAssigneeId(t1.getId(), memberId)).task(t1).user(member).build(),
                TaskAssignee.builder().id(new TaskAssigneeId(t2.getId(), memberId)).task(t2).user(member).build()
        );

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, memberId)).thenReturn(true);
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(userRepository.findById(managerId)).thenReturn(Optional.of(manager));
        when(taskAssigneeRepository.findByProjectIdAndUserId(projectId, memberId)).thenReturn(assignments);
        when(projectMemberRepository.findByProjectIdWithUser(projectId)).thenReturn(List.of());
        when(taskRepository.countStatusByProjectId(projectId)).thenReturn(List.of());

        projectService.removeMember(projectId, memberId, managerId);

        ArgumentCaptor<TaskActivityLog> logCaptor = ArgumentCaptor.forClass(TaskActivityLog.class);
        verify(taskActivityLogRepository, org.mockito.Mockito.times(2)).save(logCaptor.capture());
        assertThat(logCaptor.getAllValues())
                .extracting(TaskActivityLog::getEventType)
                .containsOnly(ActivityEventType.UNASSIGNED);
        assertThat(logCaptor.getAllValues())
                .extracting(log -> log.getTask().getTaskKey())
                .containsExactly("FIN-1", "FIN-2");

        verify(taskAssigneeRepository).deleteAll(assignments);
        verify(projectMemberRepository).deleteByIdProjectIdAndIdUserId(projectId, memberId);
    }

    @Test
    void removeMemberRejectsRemovingProjectOwner() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        User owner = User.builder().id(ownerId).email("owner@pg.dev").fullName("Owner").role(Role.MANAGER).avatarColor("#111111").build();
        Project project = Project.builder().id(projectId).projectKey("FIN").name("Fin").owner(owner).build();

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> projectService.removeMember(projectId, ownerId, ownerId))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("project owner");
    }
}
