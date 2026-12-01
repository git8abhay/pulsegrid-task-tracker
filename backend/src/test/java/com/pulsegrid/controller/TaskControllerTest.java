package com.pulsegrid.controller;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.task.TaskActivityLogDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.exception.IllegalStateTransitionException;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.CustomUserDetailsService;
import com.pulsegrid.security.JwtAuthenticationFilter;
import com.pulsegrid.security.JwtService;
import com.pulsegrid.security.ProjectGuard;
import com.pulsegrid.security.SecurityConfig;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.BulkTaskService;
import com.pulsegrid.service.TaskSearchService;
import com.pulsegrid.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TaskController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ProjectGuard.class})
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private TaskSearchService taskSearchService;

    @MockitoBean
    private BulkTaskService bulkTaskService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private ProjectMemberRepository projectMemberRepository;

    @MockitoBean
    private TaskRepository taskRepository;

    @Test
    void createTaskAllowsProjectMemberAndForbidsNonMember() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        stubToken("member-jwt", memberId, Role.MEMBER);
        stubToken("outsider-jwt", outsiderId, Role.MEMBER);

        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, memberId)).thenReturn(true);
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, outsiderId)).thenReturn(false);

        TaskDto created = new TaskDto(
                UUID.randomUUID(), "FIN-1", projectId, "FIN", "FinTech",
                "Build API", null, TaskStatus.BACKLOG, null, TaskPriority.MEDIUM,
                null, false, List.of(), List.of(), List.of(TaskStatus.IN_PROGRESS),
                Instant.now(), Instant.now(), null
        );
        when(taskService.createTask(eq(projectId), any(), eq(memberId))).thenReturn(created);

        mockMvc.perform(post("/api/projects/{projectId}/tasks", projectId)
                        .header("Authorization", "Bearer member-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Build API", "priority": "MEDIUM"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskKey").value("FIN-1"))
                .andExpect(jsonPath("$.status").value("BACKLOG"))
                .andExpect(jsonPath("$.allowedTransitions[0]").value("IN_PROGRESS"));

        mockMvc.perform(post("/api/projects/{projectId}/tasks", projectId)
                        .header("Authorization", "Bearer outsider-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Build API", "priority": "MEDIUM"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateTaskReturns400OnIllegalStateTransition() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        stubToken("member-jwt", memberId, Role.MEMBER);
        when(taskRepository.findProjectIdByTaskId(taskId)).thenReturn(Optional.of(projectId));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, memberId)).thenReturn(true);
        when(taskService.updateTask(eq(taskId), any(), eq(memberId)))
                .thenThrow(new IllegalStateTransitionException("Cannot move task FIN-2 to DONE while blocked by unfinished tasks: FIN-1"));

        mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer member-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Ship", "priority": "HIGH", "status": "DONE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Illegal State Transition"))
                .andExpect(jsonPath("$.message").value("Cannot move task FIN-2 to DONE while blocked by unfinished tasks: FIN-1"));
    }

    @Test
    void deleteTaskIsManagerOnly() throws Exception {
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID managerId = UUID.randomUUID();

        stubToken("member-jwt", memberId, Role.MEMBER);
        stubToken("manager-jwt", managerId, Role.MANAGER);

        mockMvc.perform(delete("/api/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer member-jwt"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer manager-jwt"))
                .andExpect(status().isNoContent());
    }

    @Test
    void timelineAndCommentsAreAppendOnly() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        stubToken("member-jwt", memberId, Role.MEMBER);
        when(taskRepository.findProjectIdByTaskId(taskId)).thenReturn(Optional.of(projectId));
        when(projectMemberRepository.existsByIdProjectIdAndIdUserId(projectId, memberId)).thenReturn(true);

        TaskActivityLogDto commentDto = new TaskActivityLogDto(
                UUID.randomUUID(),
                taskId,
                new UserSummaryDto(memberId, "dev@pg.dev", "Dev", Role.MEMBER, "#0D9488"),
                ActivityEventType.COMMENT,
                null,
                null,
                null,
                "Ready for QA",
                Instant.now()
        );
        when(taskService.addComment(taskId, "Ready for QA", memberId)).thenReturn(commentDto);
        when(taskService.getTimeline(taskId)).thenReturn(List.of(commentDto));

        mockMvc.perform(post("/api/tasks/{taskId}/comments", taskId)
                        .header("Authorization", "Bearer member-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"commentText": "Ready for QA"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("COMMENT"))
                .andExpect(jsonPath("$.commentText").value("Ready for QA"));

        mockMvc.perform(get("/api/tasks/{taskId}/timeline", taskId)
                        .header("Authorization", "Bearer member-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].commentText").value("Ready for QA"));
    }

    private void stubToken(String token, UUID userId, Role role) {
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(userId)
                .email(role.name().toLowerCase() + "@pulsegrid.dev")
                .passwordHash("hash")
                .fullName(role.name())
                .role(role)
                .avatarColor("#111111")
                .build());
        when(jwtService.extractUserId(token)).thenReturn(userId);
        when(userDetailsService.loadUserById(userId)).thenReturn(principal);
        when(jwtService.isTokenValid(token, principal)).thenReturn(true);
    }
}
