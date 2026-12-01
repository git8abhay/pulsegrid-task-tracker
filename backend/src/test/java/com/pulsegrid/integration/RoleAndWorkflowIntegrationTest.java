package com.pulsegrid.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleAndWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void managerLifecycleMemberCascadeAndTaskDeletion() throws Exception {
        String managerToken = login("manager@pulsegrid.io", "Manager@123");

        // Manager can fetch staff directory and all projects including archived
        mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        Project zepLog = projectRepository.findByProjectKeyIgnoreCase("ZEP-LOG").orElseThrow();
        User neha = userRepository.findByEmailIgnoreCase("neha@pulsegrid.io").orElseThrow();

        // Manager can open, archive, and restore any project
        mockMvc.perform(get("/api/projects/{id}", zepLog.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectKey").value("ZEP-LOG"));

        mockMvc.perform(patch("/api/projects/{id}/archive", zepLog.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        mockMvc.perform(patch("/api/projects/{id}/restore", zepLog.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));

        // Add Neha to ZEP-LOG, create & assign a task, then remove Neha and verify UNASSIGNED cascade
        mockMvc.perform(post("/api/projects/{id}/members", zepLog.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """.formatted(neha.getId())))
                .andExpect(status().isOk());

        MvcResult createResult = mockMvc.perform(post("/api/projects/{id}/tasks", zepLog.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Temporary dispatch check",
                                  "priority": "MEDIUM",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(neha.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignees[0].id").value(neha.getId().toString()))
                .andReturn();

        UUID tempTaskId = UUID.fromString(readJson(createResult).get("id").asText());

        mockMvc.perform(delete("/api/projects/{id}/members/{userId}", zepLog.getId(), neha.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tasks/{taskId}", tempTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignees.length()").value(0));

        MvcResult timelineResult = mockMvc.perform(get("/api/tasks/{taskId}/timeline", tempTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode timeline = readJson(timelineResult);
        assertThat(timeline.get(timeline.size() - 1).get("eventType").asText()).isEqualTo("UNASSIGNED");
        assertThat(timeline.get(timeline.size() - 1).get("oldValue").asText()).isEqualTo("Neha Kapoor");

        // Manager can hard-delete the task
        mockMvc.perform(delete("/api/tasks/{taskId}", tempTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/{taskId}", tempTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void memberPermissionsWorkflowBlockerGuardAndBoundaryIsolation() throws Exception {
        String priyaToken = login("priya@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        Project zepLog = projectRepository.findByProjectKeyIgnoreCase("ZEP-LOG").orElseThrow();
        Task zepTask = taskRepository.findByTaskKeyIgnoreCase("ZEP-LOG-4").orElseThrow();
        Task finTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-7").orElseThrow();

        // Member sees only the 2 active projects she belongs to (FIN-CORE & MED-SYNC)
        MvcResult projectsResult = mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        assertThat(projectsResult.getResponse().getContentAsString())
                .contains("FIN-CORE", "MED-SYNC")
                .doesNotContain("ZEP-LOG", "LEG-MIG");

        // Authenticated Member can fetch staff directory without passwordHash
        MvcResult usersForMember = mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andReturn();
        assertThat(usersForMember.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // Manager-only endpoints return 403 Forbidden for Member

        mockMvc.perform(post("/api/projects")
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectKey": "NEW-PRJ", "name": "Unauthorized Project"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/projects/{id}/archive", finCore.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tasks/{taskId}", finTask.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isForbidden());

        // Unauthorized project & task return 403 Forbidden for Member
        mockMvc.perform(get("/api/projects/{id}", zepLog.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/tasks/{taskId}", zepTask.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isForbidden());

        // Member creates blocker and dependent task in FIN-CORE, verifies DFS cycle & state workflow
        UUID blockerId = createTaskAs(priyaToken, finCore.getId(), "Prerequisite ledger migration");
        UUID workTaskId = createTaskAs(priyaToken, finCore.getId(), "Verify settlement rollout");

        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", workTaskId, blockerId)
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Reverse blocker forms a cycle and is rejected with 400 Bad Request
        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", blockerId, workTaskId)
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Circular dependency")));

        // Move workTask through BACKLOG -> IN_PROGRESS -> BLOCKED -> IN_PROGRESS -> IN_REVIEW
        updateTaskStatus(priyaToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_PROGRESS);
        updateTaskStatus(priyaToken, workTaskId, "Verify settlement rollout", TaskStatus.BLOCKED);
        updateTaskStatus(priyaToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_PROGRESS);
        updateTaskStatus(priyaToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_REVIEW);

        // Moving to DONE while blocker is unfinished must fail with 400
        mockMvc.perform(put("/api/tasks/{taskId}", workTaskId)
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Verify settlement rollout",
                                  "priority": "HIGH",
                                  "status": "DONE"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Illegal State Transition"));

        // Finish the blocker task, then move workTask to DONE
        updateTaskStatus(priyaToken, blockerId, "Prerequisite ledger migration", TaskStatus.IN_PROGRESS);
        updateTaskStatus(priyaToken, blockerId, "Prerequisite ledger migration", TaskStatus.IN_REVIEW);
        updateTaskStatus(priyaToken, blockerId, "Prerequisite ledger migration", TaskStatus.DONE);

        mockMvc.perform(put("/api/tasks/{taskId}", workTaskId)
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Verify settlement rollout",
                                  "priority": "HIGH",
                                  "status": "DONE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
    }

    @Test
    void bulkUpdateReportsMixedSuccessAndAccessDeniedFailuresAndAlertsResetOnDueDateChange() throws Exception {
        String priyaToken = login("priya@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        UUID readyTaskId = createTaskAs(priyaToken, finCore.getId(), "Ready for completion");
        updateTaskStatus(priyaToken, readyTaskId, "Ready for completion", TaskStatus.IN_PROGRESS);
        updateTaskStatus(priyaToken, readyTaskId, "Ready for completion", TaskStatus.IN_REVIEW);

        Task blockedFinTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-5").orElseThrow();
        Task unauthorizedZepTask = taskRepository.findByTaskKeyIgnoreCase("ZEP-LOG-4").orElseThrow();

        mockMvc.perform(post("/api/tasks/bulk")
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "taskIds": ["%s", "%s", "%s"],
                                  "action": "CHANGE_STATUS",
                                  "status": "DONE"
                                }
                                """.formatted(readyTaskId, blockedFinTask.getId(), unauthorizedZepTask.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequested").value(3))
                .andExpect(jsonPath("$.succeededCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(false))
                .andExpect(jsonPath("$.results[2].success").value(false))
                .andExpect(jsonPath("$.results[2].reason").value(org.hamcrest.Matchers.containsString("Access denied")));

        // Verify overdue alert dismissal + automatic resurface when dueDate changes
        Task priyaOverdueTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-4").orElseThrow();
        Task nehaOverdueTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-5").orElseThrow();

        // Member cannot dismiss an overdue alert they are not assigned to
        mockMvc.perform(post("/api/alerts/{taskId}/dismiss", nehaOverdueTask.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Only users assigned")));

        // Dismiss Priya's own overdue alert
        mockMvc.perform(post("/api/alerts/{taskId}/dismiss", priyaOverdueTask.getId())
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskKey").value("FIN-CORE-4"));

        MvcResult alertsAfterDismiss = mockMvc.perform(get("/api/alerts")
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(alertsAfterDismiss.getResponse().getContentAsString()).doesNotContain("FIN-CORE-4");

        // Updating dueDate to another past date by Manager automatically resurfaces the alert,
        // while Member attempting to modify dueDate or assignees receives 403 Forbidden
        String managerToken = login("manager@pulsegrid.io", "Manager@123");
        LocalDate newOverdueDate = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        mockMvc.perform(put("/api/tasks/{taskId}", priyaOverdueTask.getId())
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "URGENT",
                                  "status": "IN_PROGRESS",
                                  "dueDate": "%s"
                                }
                                """.formatted(priyaOverdueTask.getTitle(), newOverdueDate)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only managers can assign tasks or modify due dates"));

        mockMvc.perform(put("/api/tasks/{taskId}", priyaOverdueTask.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "URGENT",
                                  "status": "IN_PROGRESS",
                                  "dueDate": "%s"
                                }
                                """.formatted(priyaOverdueTask.getTitle(), newOverdueDate)))
                .andExpect(status().isOk());

        MvcResult alertsAfterDateChange = mockMvc.perform(get("/api/alerts")
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(alertsAfterDateChange.getResponse().getContentAsString()).contains("FIN-CORE-4");
    }

    @Test
    void managerHasFullAccessAcrossProjectsWithoutBeingProjectMember() throws Exception {
        String managerToken = login("manager@pulsegrid.io", "Manager@123");
        User manager = userRepository.findByEmailIgnoreCase("manager@pulsegrid.io").orElseThrow();
        User priya = userRepository.findByEmailIgnoreCase("priya@pulsegrid.io").orElseThrow();
        User rohan = userRepository.findByEmailIgnoreCase("rohan@pulsegrid.io").orElseThrow();

        // Seeded projects include manager@pulsegrid.io in project_members as a safety net
        mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        // Create a project owned by Priya so Manager is NOT in project_members
        MvcResult createdProject = mockMvc.perform(post("/api/projects")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectKey": "MGR-BYP",
                                  "name": "Manager Bypass Verification",
                                  "description": "Owned by member only",
                                  "ownerId": "%s"
                                }
                                """.formatted(priya.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].userId").value(priya.getId().toString()))
                .andReturn();

        UUID projectId = UUID.fromString(readJson(createdProject).get("id").asText());

        // Manager can read, edit, add/remove members, create/update tasks, manage blockers, comment, and archive/restore
        mockMvc.perform(get("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Manager Bypass Updated",
                                  "description": "Updated by non-member manager",
                                  "ownerId": "%s"
                                }
                                """.formatted(priya.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Manager Bypass Updated"));

        mockMvc.perform(post("/api/projects/{id}/members", projectId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """.formatted(rohan.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2));

        MvcResult task1Res = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "First manager task",
                                  "priority": "HIGH",
                                  "assigneeIds": ["%s", "%s"]
                                }
                                """.formatted(manager.getId(), priya.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignees.length()").value(2))
                .andReturn();

        UUID task1Id = UUID.fromString(readJson(task1Res).get("id").asText());
        UUID task2Id = createTaskAs(managerToken, projectId, "Blocking task");

        mockMvc.perform(put("/api/tasks/{taskId}", task1Id)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "First manager task updated",
                                  "priority": "URGENT",
                                  "status": "IN_PROGRESS",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(rohan.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", task1Id, task2Id)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(delete("/api/tasks/{taskId}/blockers/{blockingTaskId}", task1Id, task2Id)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/tasks/{taskId}/comments", task1Id)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"commentText": "Manager comment without project membership"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/projects/{id}/members/{userId}", projectId, rohan.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(1));

        mockMvc.perform(patch("/api/projects/{id}/archive", projectId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        mockMvc.perform(patch("/api/projects/{id}/restore", projectId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));
    }

    @Test
    void auditActorAttributionMemberRbacAndLiveDashboardCompletionReactivity() throws Exception {
        String managerToken = login("manager@pulsegrid.io", "Manager@123");
        String priyaToken = login("priya@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        User priya = userRepository.findByEmailIgnoreCase("priya@pulsegrid.io").orElseThrow();
        User rohan = userRepository.findByEmailIgnoreCase("rohan@pulsegrid.io").orElseThrow();

        // Manager creates a task assigned to Priya -> actor MUST be Aarav Mehta, never Priya Nair
        MvcResult createdRes = mockMvc.perform(post("/api/projects/{id}/tasks", finCore.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Audit attribution verification",
                                  "priority": "HIGH",
                                  "dueDate": "%s",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(LocalDate.now(ZoneOffset.UTC), priya.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(readJson(createdRes).get("id").asText());

        // Timeline must show Aarav Mehta created and assigned Priya Nair
        mockMvc.perform(get("/api/tasks/{taskId}/timeline", taskId)
                        .header("Authorization", bearer(priyaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$[0].actor.fullName").value("Aarav Mehta"))
                .andExpect(jsonPath("$[0].actorName").value("Aarav Mehta"))
                .andExpect(jsonPath("$[1].eventType").value("ASSIGNED"))
                .andExpect(jsonPath("$[1].actor.fullName").value("Aarav Mehta"))
                .andExpect(jsonPath("$[1].actorName").value("Aarav Mehta"))
                .andExpect(jsonPath("$[1].newValue").value("Priya Nair"));

        // Member cannot reassign or change dueDate (403 Forbidden with exact message)
        mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Audit attribution verification",
                                  "priority": "HIGH",
                                  "dueDate": "%s",
                                  "status": "BACKLOG",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(LocalDate.now(ZoneOffset.UTC), rohan.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only managers can assign tasks or modify due dates"));

        mockMvc.perform(post("/api/tasks/bulk")
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "taskIds": ["%s"],
                                  "action": "ASSIGN_USER",
                                  "userId": "%s"
                                }
                                """.formatted(taskId, rohan.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only managers can assign tasks or modify due dates"));

        // Capture baseline dashboard KPIs
        JsonNode beforeDash = readJson(mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andReturn());
        long beforeCompletedThisWeek = beforeDash.get("completedThisWeek").asLong();
        JsonNode beforeWeekly = beforeDash.get("weeklyCompletions");
        long beforeCurrentWeekCount = beforeWeekly.get(beforeWeekly.size() - 1).get("completedCount").asLong();

        // Member transitions status (sending unchanged dueDate & assigneeIds) -> BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE
        String sameDueDate = LocalDate.now(ZoneOffset.UTC).toString();
        for (TaskStatus next : new TaskStatus[]{TaskStatus.IN_PROGRESS, TaskStatus.IN_REVIEW, TaskStatus.DONE}) {
            mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                            .header("Authorization", bearer(priyaToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "title": "Audit attribution verification",
                                      "priority": "HIGH",
                                      "dueDate": "%s",
                                      "status": "%s",
                                      "assigneeIds": ["%s"]
                                    }
                                    """.formatted(sameDueDate, next.name(), priya.getId())))
                    .andExpect(status().isOk());
        }

        // Dashboard immediately reflects +1 in completedThisWeek and current week's bar
        JsonNode afterDoneDash = readJson(mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(afterDoneDash.get("completedThisWeek").asLong()).isEqualTo(beforeCompletedThisWeek + 1);
        JsonNode afterDoneWeekly = afterDoneDash.get("weeklyCompletions");
        assertThat(afterDoneWeekly.get(afterDoneWeekly.size() - 1).get("completedCount").asLong())
                .isEqualTo(beforeCurrentWeekCount + 1);

        // Reopen from DONE -> IN_PROGRESS clears completedAt and restores dashboard counts
        mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(priyaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Audit attribution verification",
                                  "priority": "HIGH",
                                  "dueDate": "%s",
                                  "status": "IN_PROGRESS",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(sameDueDate, priya.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").isEmpty());

        JsonNode afterReopenDash = readJson(mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(afterReopenDash.get("completedThisWeek").asLong()).isEqualTo(beforeCompletedThisWeek);
        JsonNode afterReopenWeekly = afterReopenDash.get("weeklyCompletions");
        assertThat(afterReopenWeekly.get(afterReopenWeekly.size() - 1).get("completedCount").asLong())
                .isEqualTo(beforeCurrentWeekCount);

        // Clean up created task
        mockMvc.perform(delete("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).get("token").asText();
    }

    private UUID createTaskAs(String token, UUID projectId, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/projects/{projectId}/tasks", projectId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "%s"
                                }
                                """.formatted(title, TaskPriority.HIGH.name())))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(readJson(result).get("id").asText());
    }

    private void updateTaskStatus(String token, UUID taskId, String title, TaskStatus statusValue) throws Exception {
        mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "HIGH",
                                  "status": "%s"
                                }
                                """.formatted(title, statusValue.name())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(statusValue.name()));
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
