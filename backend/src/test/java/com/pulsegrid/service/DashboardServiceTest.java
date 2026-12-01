package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.dashboard.DashboardResponse;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskAssigneeRepository taskAssigneeRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void computesKpisStatusCountsAssigneeWorkloadAndEightWeekSeries() {
        UUID managerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        User manager = User.builder()
                .id(managerId).email("manager@pulsegrid.io").passwordHash("h")
                .fullName("Aarav Mehta").role(Role.MANAGER).avatarColor("#4F46E5").build();
        User priya = User.builder()
                .id(memberId).email("priya@pulsegrid.io").passwordHash("h")
                .fullName("Priya Nair").role(Role.MEMBER).avatarColor("#0D9488").build();

        Project project = Project.builder().id(projectId).projectKey("FIN-CORE").name("FinTech Core").archived(false).build();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        Task overdueTask = Task.builder()
                .id(UUID.randomUUID()).taskKey("FIN-CORE-1").project(project)
                .status(TaskStatus.IN_PROGRESS).priority(TaskPriority.HIGH)
                .dueDate(today.minusDays(2)).build();
        Task dueTodayTask = Task.builder()
                .id(UUID.randomUUID()).taskKey("FIN-CORE-2").project(project)
                .status(TaskStatus.BACKLOG).priority(TaskPriority.MEDIUM)
                .dueDate(today).build();
        Task completedRecent = Task.builder()
                .id(UUID.randomUUID()).taskKey("FIN-CORE-3").project(project)
                .status(TaskStatus.DONE).priority(TaskPriority.LOW)
                .completedAt(Instant.now()).build();

        when(projectRepository.findByArchivedFalseOrderByUpdatedAtDesc()).thenReturn(List.of(project));
        when(taskRepository.findActiveTasksByProjectIds(List.of(projectId)))
                .thenReturn(List.of(overdueTask, dueTodayTask, completedRecent));
        when(projectMemberRepository.findByProjectIdInWithUser(List.of(projectId))).thenReturn(List.of(
                ProjectMember.builder().id(new ProjectMemberId(projectId, memberId)).project(project).user(priya).build()
        ));
        when(taskAssigneeRepository.findByTaskIdInWithUser(List.of(overdueTask.getId(), dueTodayTask.getId(), completedRecent.getId())))
                .thenReturn(List.of(
                        TaskAssignee.builder().id(new TaskAssigneeId(overdueTask.getId(), memberId)).task(overdueTask).user(priya).build(),
                        TaskAssignee.builder().id(new TaskAssigneeId(completedRecent.getId(), memberId)).task(completedRecent).user(priya).build()
                ));

        DashboardResponse response = dashboardService.getDashboard(UserPrincipal.from(manager));

        assertThat(response.openTasks()).isEqualTo(2);
        assertThat(response.overdueTasks()).isEqualTo(1);
        assertThat(response.dueThisWeek()).isEqualTo(1);
        assertThat(response.completedThisWeek()).isEqualTo(1);
        assertThat(response.byStatus().get(TaskStatus.IN_PROGRESS)).isEqualTo(1);
        assertThat(response.byStatus().get(TaskStatus.DONE)).isEqualTo(1);
        assertThat(response.byAssignee()).hasSize(1);
        assertThat(response.byAssignee().getFirst().openCount()).isEqualTo(1);
        assertThat(response.byAssignee().getFirst().overdueCount()).isEqualTo(1);
        assertThat(response.byAssignee().getFirst().completedCount()).isEqualTo(1);
        assertThat(response.weeklyCompletions()).hasSize(8);
        assertThat(response.weeklyCompletions().getLast().completedCount()).isEqualTo(1);
    }
}
