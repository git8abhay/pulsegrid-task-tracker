package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.TaskFilterCriteria;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskSearchServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private TaskDtoMapper taskDtoMapper;

    @InjectMocks
    private TaskSearchService taskSearchService;

    @Test
    void writeTasksCsvEscapesCommasAndQuotesProperly() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).projectKey("FIN-CORE").name("FinTech Core Ledger").build();
        Task task = Task.builder().id(taskId).taskKey("FIN-CORE-1").project(project).build();

        UserSummaryDto yash = new UserSummaryDto(UUID.randomUUID(), "yash@pulsegrid.io", "Yash Gupta", Role.MEMBER, "#0D9488");
        UserSummaryDto aaditya = new UserSummaryDto(UUID.randomUUID(), "aaditya@pulsegrid.io", "Aaditya Upadhyay", Role.MEMBER, "#D97706");

        TaskDto dto = new TaskDto(
                taskId,
                "FIN-CORE-1",
                projectId,
                "FIN-CORE",
                "FinTech Core Ledger",
                "Reconcile \"ACH, Wire\" ledger",
                null,
                TaskStatus.IN_PROGRESS,
                null,
                TaskPriority.HIGH,
                LocalDate.of(2026, 12, 10),
                false,
                List.of(yash, aaditya),
                List.of(),
                List.of(TaskStatus.IN_REVIEW, TaskStatus.BLOCKED),
                Instant.parse("2026-11-20T10:00:00Z"),
                Instant.parse("2026-12-01T08:30:00Z"),
                null
        );

        when(taskRepository.findAll(any(Specification.class))).thenReturn(List.of(task));
        when(taskDtoMapper.toDtos(List.of(task))).thenReturn(List.of(dto));

        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(UUID.randomUUID())
                .email("abhay@pulsegrid.io")
                .passwordHash("hash")
                .fullName("Abhay Chauhan")
                .role(Role.MANAGER)
                .avatarColor("#4F46E5")
                .build());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        taskSearchService.writeTasksCsv(
                new TaskFilterCriteria(null, null, null, null, null, null, "updatedAt", "desc"),
                principal,
                out
        );

        String csv = out.toString(StandardCharsets.UTF_8);
        String[] lines = csv.trim().split("\\R");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).isEqualTo("Task Key,Project,Title,Status,Priority,Due Date,Assignees,Updated At");
        assertThat(lines[1]).isEqualTo(
                "FIN-CORE-1,FinTech Core Ledger,\"Reconcile \"\"ACH, Wire\"\" ledger\",IN_PROGRESS,HIGH,2026-12-10,\"Yash Gupta, Aaditya Upadhyay\",2026-12-01T08:30:00Z"
        );
    }
}
