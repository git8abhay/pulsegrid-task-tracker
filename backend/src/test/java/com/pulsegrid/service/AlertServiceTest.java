package com.pulsegrid.service;

import com.pulsegrid.domain.entity.AlertDismissal;
import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.alert.AlertsResponse;
import com.pulsegrid.dto.alert.DismissAlertResponse;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private TaskAssigneeRepository taskAssigneeRepository;
    @Mock
    private AlertDismissalRepository alertDismissalRepository;
    @Mock
    private TaskCommentMentionRepository taskCommentMentionRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AlertService alertService;

    @Test
    void alertResurfacesAutomaticallyWhenDueDateChangesAfterDismissal() {
        UUID memberId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        User member = User.builder()
                .id(memberId).email("yash@pulsegrid.io").passwordHash("h")
                .fullName("Yash Gupta").role(Role.MEMBER).avatarColor("#0D9488").build();
        Project project = Project.builder().id(projectId).projectKey("FIN-CORE").name("FinTech Core").archived(false).build();

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate oldDueDate = today.minusDays(5);
        LocalDate newDueDate = today.minusDays(2);

        Task overdueTask = Task.builder()
                .id(taskId).taskKey("FIN-CORE-4").project(project)
                .title("Fix webhook signature").status(TaskStatus.IN_PROGRESS)
                .priority(TaskPriority.URGENT).dueDate(newDueDate).build();

        AlertDismissal staleDismissal = AlertDismissal.builder()
                .id(UUID.randomUUID()).task(overdueTask).user(member)
                .dismissedForDueDate(oldDueDate).dismissedAt(Instant.now()).build();

        when(projectRepository.findActiveProjectsByMemberId(memberId)).thenReturn(List.of(project));
        when(taskRepository.findOverdueTasksInProjects(List.of(projectId), today, TaskStatus.DONE))
                .thenReturn(List.of(overdueTask));
        when(alertDismissalRepository.findByUserId(memberId)).thenReturn(List.of(staleDismissal));
        when(taskAssigneeRepository.findByTaskIdInWithUser(List.of(taskId))).thenReturn(List.of(
                TaskAssignee.builder().id(new TaskAssigneeId(taskId, memberId)).task(overdueTask).user(member).build()
        ));

        AlertsResponse response = alertService.getAlerts(UserPrincipal.from(member));

        assertThat(response.myAlerts()).hasSize(1);
        assertThat(response.myAlerts().getFirst().taskKey()).isEqualTo("FIN-CORE-4");
        assertThat(response.myAlerts().getFirst().daysOverdue()).isEqualTo(2);
    }

    @Test
    void dismissAlertRejectsUnassignedUserAndUpsertsForAssignee() {
        UUID userId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        Project project = Project.builder().id(UUID.randomUUID()).projectKey("FIN-CORE").name("FinTech").archived(false).build();
        User user = User.builder().id(userId).email("yash@pulsegrid.io").fullName("Yash").role(Role.MEMBER).build();
        LocalDate overdueDate = LocalDate.now(ZoneOffset.UTC).minusDays(3);
        Task task = Task.builder()
                .id(taskId).taskKey("FIN-CORE-9").project(project)
                .status(TaskStatus.IN_PROGRESS).dueDate(overdueDate).build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(taskAssigneeRepository.existsByIdTaskIdAndIdUserId(taskId, userId)).thenReturn(false);

        assertThatThrownBy(() -> alertService.dismissAlert(taskId, userId))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("Only users assigned");

        when(taskAssigneeRepository.existsByIdTaskIdAndIdUserId(taskId, userId)).thenReturn(true);
        when(alertDismissalRepository.findByTaskIdAndUserId(taskId, userId)).thenReturn(Optional.empty());
        when(alertDismissalRepository.save(any(AlertDismissal.class))).thenAnswer(inv -> inv.getArgument(0));

        DismissAlertResponse dismissed = alertService.dismissAlert(taskId, userId);
        assertThat(dismissed.taskKey()).isEqualTo("FIN-CORE-9");
        assertThat(dismissed.dismissedForDueDate()).isEqualTo(overdueDate);
    }
}
