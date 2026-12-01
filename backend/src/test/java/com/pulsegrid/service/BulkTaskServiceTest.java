package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.task.BulkTaskAction;
import com.pulsegrid.dto.task.BulkTaskItemResult;
import com.pulsegrid.dto.task.BulkTaskRequest;
import com.pulsegrid.dto.task.BulkTaskResponse;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BulkTaskServiceTest {

    @Mock
    private BulkTaskItemProcessor bulkTaskItemProcessor;

    @InjectMocks
    private BulkTaskService bulkTaskService;

    @Test
    void executeBulkAggregatesPartialSuccessesAndFailures() {
        UUID task1 = UUID.randomUUID();
        UUID task2 = UUID.randomUUID();
        UUID task3 = UUID.randomUUID();
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(UUID.randomUUID())
                .email("manager@pulsegrid.io")
                .passwordHash("hash")
                .fullName("Aarav Mehta")
                .role(Role.MANAGER)
                .avatarColor("#4F46E5")
                .build());

        BulkTaskRequest request = new BulkTaskRequest(
                List.of(task1, task2, task3),
                BulkTaskAction.CHANGE_STATUS,
                TaskStatus.DONE,
                null,
                null
        );

        when(bulkTaskItemProcessor.processTask(task1, request, principal))
                .thenReturn(new BulkTaskItemResult(task1, "FIN-CORE-1", true, "Updated successfully"));
        when(bulkTaskItemProcessor.processTask(task2, request, principal))
                .thenThrow(new BulkItemFailureException("FIN-CORE-2", "Blocked by unfinished tasks: FIN-CORE-1"));
        when(bulkTaskItemProcessor.processTask(task3, request, principal))
                .thenReturn(new BulkTaskItemResult(task3, "FIN-CORE-3", true, "Updated successfully"));

        BulkTaskResponse response = bulkTaskService.executeBulk(request, principal);

        assertThat(response.totalRequested()).isEqualTo(3);
        assertThat(response.succeededCount()).isEqualTo(2);
        assertThat(response.failedCount()).isEqualTo(1);
        assertThat(response.results()).hasSize(3);
        assertThat(response.results().get(1).taskKey()).isEqualTo("FIN-CORE-2");
        assertThat(response.results().get(1).success()).isFalse();
        assertThat(response.results().get(1).reason()).contains("Blocked by unfinished tasks");
    }

    @Test
    void executeBulkRejectsMissingActionParameters() {
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(UUID.randomUUID())
                .email("manager@pulsegrid.io")
                .passwordHash("hash")
                .fullName("Aarav Mehta")
                .role(Role.MANAGER)
                .avatarColor("#4F46E5")
                .build());

        BulkTaskRequest missingStatus = new BulkTaskRequest(
                List.of(UUID.randomUUID()),
                BulkTaskAction.CHANGE_STATUS,
                null,
                null,
                null
        );

        assertThatThrownBy(() -> bulkTaskService.executeBulk(missingStatus, principal))
                .isInstanceOf(DomainRuleException.class)
                .hasMessageContaining("status is required");
    }

    @Test
    void executeBulkRejectsMemberForAssignmentAndDueDateActions() {
        UserPrincipal member = UserPrincipal.from(User.builder()
                .id(UUID.randomUUID())
                .email("priya@pulsegrid.io")
                .passwordHash("hash")
                .fullName("Priya Nair")
                .role(Role.MEMBER)
                .avatarColor("#0D9488")
                .build());

        BulkTaskRequest assignReq = new BulkTaskRequest(
                List.of(UUID.randomUUID()),
                BulkTaskAction.ASSIGN_USER,
                null,
                UUID.randomUUID(),
                null
        );

        assertThatThrownBy(() -> bulkTaskService.executeBulk(assignReq, member))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only managers can assign tasks or modify due dates");
    }
}
