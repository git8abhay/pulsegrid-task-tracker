package com.pulsegrid.domain.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.exception.IllegalStateTransitionException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskStateMachineTest {

    private final TaskStateMachine stateMachine = new TaskStateMachine();

    @Test
    void enforcesForwardLifecycleBlockRestoreAndReopenWithCompletedAt() {
        Task task = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("FIN-1")
                .status(TaskStatus.BACKLOG)
                .build();

        assertThat(stateMachine.getAllowedTransitions(task)).containsExactly(TaskStatus.IN_PROGRESS);

        stateMachine.transition(task, TaskStatus.IN_PROGRESS, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);

        // Block from IN_PROGRESS -> saves previousStatusBeforeBlock
        stateMachine.transition(task, TaskStatus.BLOCKED, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.BLOCKED);
        assertThat(task.getPreviousStatusBeforeBlock()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(stateMachine.getAllowedTransitions(task)).containsExactly(TaskStatus.IN_PROGRESS);

        // Unblock restores IN_PROGRESS and clears previousStatusBeforeBlock
        stateMachine.transition(task, TaskStatus.IN_PROGRESS, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(task.getPreviousStatusBeforeBlock()).isNull();

        // Move to IN_REVIEW -> BLOCKED -> IN_REVIEW
        stateMachine.transition(task, TaskStatus.IN_REVIEW, List.of());
        stateMachine.transition(task, TaskStatus.BLOCKED, List.of());
        assertThat(task.getPreviousStatusBeforeBlock()).isEqualTo(TaskStatus.IN_REVIEW);
        stateMachine.transition(task, TaskStatus.IN_REVIEW, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
        assertThat(task.getPreviousStatusBeforeBlock()).isNull();

        // Complete -> sets completedAt
        stateMachine.transition(task, TaskStatus.DONE, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(task.getCompletedAt()).isNotNull();

        // Reopen -> clears completedAt
        stateMachine.transition(task, TaskStatus.BACKLOG, List.of());
        assertThat(task.getStatus()).isEqualTo(TaskStatus.BACKLOG);
        assertThat(task.getCompletedAt()).isNull();
    }

    @Test
    void rejectsDoneTransitionWhenAnyBlockerIsUnfinished() {
        Task task = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("FIN-3")
                .status(TaskStatus.IN_REVIEW)
                .build();
        Task finishedBlocker = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("FIN-1")
                .status(TaskStatus.DONE)
                .build();
        Task openBlocker = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("FIN-2")
                .status(TaskStatus.IN_PROGRESS)
                .build();

        assertThat(stateMachine.getAllowedTransitions(task, List.of(finishedBlocker, openBlocker)))
                .containsExactly(TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS);

        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.DONE, List.of(finishedBlocker, openBlocker)))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("FIN-2")
                .hasMessageNotContaining("FIN-1");

        // Succeeds once blocker is DONE
        openBlocker.setStatus(TaskStatus.DONE);
        stateMachine.transition(task, TaskStatus.DONE, List.of(finishedBlocker, openBlocker));
        assertThat(task.getStatus()).isEqualTo(TaskStatus.DONE);
    }

    @Test
    void rejectsIllegalJumpAndReportsAllowedTransitions() {
        Task task = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("OPS-4")
                .status(TaskStatus.BACKLOG)
                .build();

        assertThatThrownBy(() -> stateMachine.transition(task, TaskStatus.DONE, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("BACKLOG")
                .hasMessageContaining("DONE")
                .hasMessageContaining("IN_PROGRESS");

        Task blocked = Task.builder()
                .id(UUID.randomUUID())
                .taskKey("OPS-5")
                .status(TaskStatus.BLOCKED)
                .previousStatusBeforeBlock(TaskStatus.IN_REVIEW)
                .build();

        assertThatThrownBy(() -> stateMachine.transition(blocked, TaskStatus.IN_PROGRESS, List.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("Allowed transitions from BLOCKED: [IN_REVIEW]");
    }
}
