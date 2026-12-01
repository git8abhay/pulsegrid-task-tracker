package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskDependencyServiceTest {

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
    void rejectsCircularDependencyWithExactCycleChain() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).projectKey("FIN").name("Fin").build();

        Task fin1 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-1").project(project).title("Task 1").build();
        Task fin2 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-2").project(project).title("Task 2").build();
        Task fin3 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-3").project(project).title("Task 3").build();

        // Existing chain: FIN-3 is blocked by FIN-2, FIN-2 is blocked by FIN-1.
        // Attempting to make FIN-1 blocked by FIN-3 creates cycle: FIN-1 -> FIN-3 -> FIN-2 -> FIN-1.
        TaskDependency dep1 = TaskDependency.builder()
                .id(new TaskDependencyId(fin3.getId(), fin2.getId()))
                .task(fin3)
                .blockingTask(fin2)
                .build();
        TaskDependency dep2 = TaskDependency.builder()
                .id(new TaskDependencyId(fin2.getId(), fin1.getId()))
                .task(fin2)
                .blockingTask(fin1)
                .build();

        when(taskRepository.findById(fin1.getId())).thenReturn(Optional.of(fin1));
        when(taskRepository.findById(fin3.getId())).thenReturn(Optional.of(fin3));
        when(taskDependencyRepository.existsById(new TaskDependencyId(fin1.getId(), fin3.getId()))).thenReturn(false);
        when(taskDependencyRepository.findByProjectIdWithTasks(projectId)).thenReturn(List.of(dep1, dep2));

        assertThatThrownBy(() -> taskDependencyService.addBlocker(fin1.getId(), fin3.getId(), UUID.randomUUID()))
                .isInstanceOf(DomainRuleException.class)
                .hasMessage("Circular dependency rejected: FIN-1 -> FIN-3 -> FIN-2 -> FIN-1");
    }

    @Test
    void rejectsSelfBlockingAndCrossProjectBlocking() {
        Project p1 = Project.builder().id(UUID.randomUUID()).projectKey("FIN").name("Fin").build();
        Project p2 = Project.builder().id(UUID.randomUUID()).projectKey("OPS").name("Ops").build();
        Task t1 = Task.builder().id(UUID.randomUUID()).taskKey("FIN-1").project(p1).title("T1").build();
        Task t2 = Task.builder().id(UUID.randomUUID()).taskKey("OPS-1").project(p2).title("T2").build();

        assertThatThrownBy(() -> taskDependencyService.addBlocker(t1.getId(), t1.getId(), UUID.randomUUID()))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("cannot block itself");

        when(taskRepository.findById(t1.getId())).thenReturn(Optional.of(t1));
        when(taskRepository.findById(t2.getId())).thenReturn(Optional.of(t2));

        assertThatThrownBy(() -> taskDependencyService.addBlocker(t1.getId(), t2.getId(), UUID.randomUUID()))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("same project");
    }
}
