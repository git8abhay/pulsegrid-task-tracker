package com.pulsegrid.domain.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.task.TaskBlockerDto;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.exception.IllegalStateTransitionException;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.service.TaskDependencyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused JUnit 5 suite verifying task lifecycle transitions, block-state restoration,
 * unfinished-blocker completion guards, and DFS circular dependency detection.
 */
@ExtendWith(MockitoExtension.class)
class TaskStateMachineAndCycleTest {

    private final TaskStateMachine stateMachine = new TaskStateMachine();

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskDependencyRepository taskDependencyRepository;
    @Mock
    private TaskActivityLogRepository taskActivityLogRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private TaskDependencyService taskDependencyService;

    @Test
    void allowsLegalLifecycleTransitionsAndRejectsIllegalJumps() {
        Task task = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("FIN-10")
                .status(TaskStatus.BACKLOG)
                .priority(TaskPriority.HIGH)
                .build();

        // Illegal jumps from BACKLOG
        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.DONE, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("BACKLOG")
                .hasMessageContaining("DONE");
        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.BLOCKED, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.IN_REVIEW, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class);

        // Legal forward progression: BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE
        stateMachine.transition(task, TaskStatus.IN_PROGRESS, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);

        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.DONE, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.BACKLOG, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class);

        stateMachine.transition(task, TaskStatus.IN_REVIEW, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);

        stateMachine.transition(task, TaskStatus.DONE, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(task.getCompletedAt()).isNotNull();

        // Legal reopen from DONE -> IN_PROGRESS clears completedAt
        stateMachine.transition(task, TaskStatus.IN_PROGRESS, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(task.getCompletedAt()).isNull();
    }

    @Test
    void restoresExactPreviousStatusWhenUnblockingFromBlocked() {
        Task fromInProgress = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("ZEP-1")
                .status(TaskStatus.IN_PROGRESS)
                .build();

        stateMachine.transition(fromInProgress, TaskStatus.BLOCKED, List.of());
        assertThat(fromInProgress.getStatus()).isEqualTo(TaskStatus.BLOCKED);
        assertThat(fromInProgress.getPreviousStatusBeforeBlock()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(stateMachine.getAllowedTransitions(fromInProgress)).containsExactly(TaskStatus.IN_PROGRESS);

        // Cannot skip directly to IN_REVIEW while blocked from IN_PROGRESS
        assertThatThrownBy(() -> stateMachine.transition(fromInProgress, TaskStatus.IN_REVIEW, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("[IN_PROGRESS]");

        stateMachine.transition(fromInProgress, TaskStatus.IN_PROGRESS, List.of());
        assertThat(fromInProgress.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(fromInProgress.getPreviousStatusBeforeBlock()).isNull();

        Task fromInReview = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("ZEP-2")
                .status(TaskStatus.IN_REVIEW)
                .build();

        stateMachine.transition(fromInReview, TaskStatus.BLOCKED, List.of());
        assertThat(fromInReview.getPreviousStatusBeforeBlock()).isEqualTo(TaskStatus.IN_REVIEW);
        assertThat(stateMachine.getAllowedTransitions(fromInReview)).containsExactly(TaskStatus.IN_REVIEW);

        // Cannot unblock back to IN_PROGRESS when blocked from IN_REVIEW
        assertThatThrownBy(() -> stateMachine.transition(fromInReview, TaskStatus.IN_PROGRESS, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("[IN_REVIEW]");

        stateMachine.transition(fromInReview, TaskStatus.IN_REVIEW, List.of());
        assertThat(fromInReview.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
        assertThat(fromInReview.getPreviousStatusBeforeBlock()).isNull();
    }

    @Test
    void rejectsDoneTransitionWhenAnyBlockerIsUnfinished() {
        Task blockedWork = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("MED-9")
                .status(TaskStatus.IN_REVIEW)
                .build();

        Task doneBlocker = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("MED-1")
                .status(TaskStatus.DONE)
                .build();
        Task blockedBlocker = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("MED-2")
                .status(TaskStatus.BLOCKED)
                .previousStatusBeforeBlock(TaskStatus.IN_PROGRESS)
                .build();
        Task backlogBlocker = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("MED-3")
                .status(TaskStatus.BACKLOG)
                .build();

        List<Task> blockers = List.of(doneBlocker, blockedBlocker, backlogBlocker);
        assertThat(stateMachine.getAllowedTransitions(blockedWork, blockers))
                .containsExactly(TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS)
                .doesNotContain(TaskStatus.DONE);

        assertThatThrownBy(() -> stateMachine.transition(blockedWork, TaskStatus.DONE, blockers))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("MED-2")
                .hasMessageContaining("MED-3")
                .hasMessageNotContaining("MED-1");

        // Completing remaining blockers unlocks DONE
        blockedBlocker.setStatus(TaskStatus.DONE);
        backlogBlocker.setStatus(TaskStatus.DONE);
        assertThat(stateMachine.getAllowedTransitions(blockedWork, blockers))
                .containsExactly(TaskStatus.DONE, TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS);

        stateMachine.transition(blockedWork, TaskStatus.DONE, blockers);
        assertThat(blockedWork.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(blockedWork.getCompletedAt()).isNotNull();
    }

    @Test
    void detectsDirectAndTransitiveCircularDependenciesViaDfsAndAllowsValidDag() {
        UUID projectId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).projectKey("OPS").name("Ops").build();
        User actor = User.builder().id(actorId).email("mgr@pulsegrid.io").fullName("Mgr").role(Role.MANAGER).avatarColor("#4F46E5").build();

        Task t1 = Task.builder().id(UUID.randomUUID()).taskKey("OPS-1").project(project).title("T1").status(TaskStatus.BACKLOG).priority(TaskPriority.MEDIUM).build();
        Task t2 = Task.builder().id(UUID.randomUUID()).taskKey("OPS-2").project(project).title("T2").status(TaskStatus.BACKLOG).priority(TaskPriority.MEDIUM).build();
        Task t3 = Task.builder().id(UUID.randomUUID()).taskKey("OPS-3").project(project).title("T3").status(TaskStatus.BACKLOG).priority(TaskPriority.MEDIUM).build();
        Task t4 = Task.builder().id(UUID.randomUUID()).taskKey("OPS-4").project(project).title("T4").status(TaskStatus.BACKLOG).priority(TaskPriority.MEDIUM).build();

        // Existing chain: OPS-4 <- OPS-3 <- OPS-2 <- OPS-1 (OPS-4 blocked by OPS-3, etc.)
        TaskDependency d43 = TaskDependency.builder().id(new TaskDependencyId(t4.getId(), t3.getId())).task(t4).blockingTask(t3).build();
        TaskDependency d32 = TaskDependency.builder().id(new TaskDependencyId(t3.getId(), t2.getId())).task(t3).blockingTask(t2).build();
        TaskDependency d21 = TaskDependency.builder().id(new TaskDependencyId(t2.getId(), t1.getId())).task(t2).blockingTask(t1).build();

        when(taskRepository.findById(t1.getId())).thenReturn(Optional.of(t1));
        when(taskRepository.findById(t4.getId())).thenReturn(Optional.of(t4));
        when(taskDependencyRepository.existsById(new TaskDependencyId(t1.getId(), t4.getId()))).thenReturn(false);
        when(taskDependencyRepository.findByProjectIdWithTasks(projectId)).thenReturn(List.of(d43, d32, d21));

        assertThatThrownBy(() -> taskDependencyService.addBlocker(t1.getId(), t4.getId(), actorId))
                .isInstanceOf(DomainRuleException.class)
                .hasMessage("Circular dependency rejected: OPS-1 -> OPS-4 -> OPS-3 -> OPS-2 -> OPS-1");

        verify(taskDependencyRepository, never()).save(any());

        // Valid diamond DAG edge: OPS-4 blocked by OPS-1 (already reachable, not a cycle)
        when(taskDependencyRepository.existsById(new TaskDependencyId(t4.getId(), t1.getId()))).thenReturn(false);
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(taskDependencyRepository.findByTaskIdWithBlockingTask(t4.getId())).thenReturn(List.of(d43));

        List<TaskBlockerDto> result = taskDependencyService.addBlocker(t4.getId(), t1.getId(), actorId);
        assertThat(result).hasSize(1);
        verify(taskDependencyRepository).save(any(TaskDependency.class));
    }
}
