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
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");

        // Manager can fetch staff directory and all projects including archived
        mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));

        mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        Project zepLog = projectRepository.findByProjectKeyIgnoreCase("ZEP-LOG").orElseThrow();
        User aditi = userRepository.findByEmailIgnoreCase("aditi@pulsegrid.io").orElseThrow();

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

        // Add Aditi to ZEP-LOG, create & assign a task, then remove Aditi and verify UNASSIGNED cascade
        mockMvc.perform(post("/api/projects/{id}/members", zepLog.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """.formatted(aditi.getId())))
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
                                """.formatted(aditi.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignees[0].id").value(aditi.getId().toString()))
                .andReturn();

        UUID tempTaskId = UUID.fromString(readJson(createResult).get("id").asText());

        mockMvc.perform(delete("/api/projects/{id}/members/{userId}", zepLog.getId(), aditi.getId())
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
        assertThat(timeline.get(timeline.size() - 1).get("oldValue").asText()).isEqualTo("Aditi Yadav");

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
        String yashToken = login("yash@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        Project zepLog = projectRepository.findByProjectKeyIgnoreCase("ZEP-LOG").orElseThrow();
        Task zepTask = taskRepository.findByTaskKeyIgnoreCase("ZEP-LOG-4").orElseThrow();
        Task finTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-7").orElseThrow();

        // Member sees only the 2 active projects he belongs to (FIN-CORE & MED-SYNC)
        MvcResult projectsResult = mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        assertThat(projectsResult.getResponse().getContentAsString())
                .contains("FIN-CORE", "MED-SYNC")
                .doesNotContain("ZEP-LOG", "LEG-MIG");

        // Authenticated Member can fetch staff directory without passwordHash
        MvcResult usersForMember = mockMvc.perform(get("/api/users")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andReturn();
        assertThat(usersForMember.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // Manager-only endpoints return 403 Forbidden for Member

        mockMvc.perform(post("/api/projects")
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectKey": "NEW-PRJ", "name": "Unauthorized Project"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/projects/{id}/archive", finCore.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tasks/{taskId}", finTask.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        // Unauthorized project & task return 403 Forbidden for Member
        mockMvc.perform(get("/api/projects/{id}", zepLog.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/tasks/{taskId}", zepTask.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        // Member creates blocker and dependent task in FIN-CORE, verifies DFS cycle & state workflow
        UUID blockerId = createTaskAs(yashToken, finCore.getId(), "Prerequisite ledger migration");
        UUID workTaskId = createTaskAs(yashToken, finCore.getId(), "Verify settlement rollout");

        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", workTaskId, blockerId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Reverse blocker forms a cycle and is rejected with 400 Bad Request
        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", blockerId, workTaskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Circular dependency")));

        // Move workTask through BACKLOG -> IN_PROGRESS -> BLOCKED -> IN_PROGRESS -> IN_REVIEW
        updateTaskStatus(yashToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_PROGRESS);
        updateTaskStatus(yashToken, workTaskId, "Verify settlement rollout", TaskStatus.BLOCKED);
        updateTaskStatus(yashToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_PROGRESS);
        updateTaskStatus(yashToken, workTaskId, "Verify settlement rollout", TaskStatus.IN_REVIEW);

        // Moving to DONE while blocker is unfinished must fail with 400
        mockMvc.perform(put("/api/tasks/{taskId}", workTaskId)
                        .header("Authorization", bearer(yashToken))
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
        updateTaskStatus(yashToken, blockerId, "Prerequisite ledger migration", TaskStatus.IN_PROGRESS);
        updateTaskStatus(yashToken, blockerId, "Prerequisite ledger migration", TaskStatus.IN_REVIEW);
        updateTaskStatus(yashToken, blockerId, "Prerequisite ledger migration", TaskStatus.DONE);

        mockMvc.perform(put("/api/tasks/{taskId}", workTaskId)
                        .header("Authorization", bearer(yashToken))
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
        String yashToken = login("yash@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        UUID readyTaskId = createTaskAs(yashToken, finCore.getId(), "Ready for completion");
        updateTaskStatus(yashToken, readyTaskId, "Ready for completion", TaskStatus.IN_PROGRESS);
        updateTaskStatus(yashToken, readyTaskId, "Ready for completion", TaskStatus.IN_REVIEW);

        Task blockedFinTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-5").orElseThrow();
        Task unauthorizedZepTask = taskRepository.findByTaskKeyIgnoreCase("ZEP-LOG-4").orElseThrow();

        mockMvc.perform(post("/api/tasks/bulk")
                        .header("Authorization", bearer(yashToken))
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
        Task yashOverdueTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-4").orElseThrow();
        Task aditiOverdueTask = taskRepository.findByTaskKeyIgnoreCase("FIN-CORE-5").orElseThrow();

        // Member cannot dismiss an overdue alert they are not assigned to
        mockMvc.perform(post("/api/alerts/{taskId}/dismiss", aditiOverdueTask.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Only users assigned")));

        // Dismiss Yash's own overdue alert
        mockMvc.perform(post("/api/alerts/{taskId}/dismiss", yashOverdueTask.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskKey").value("FIN-CORE-4"));

        MvcResult alertsAfterDismiss = mockMvc.perform(get("/api/alerts")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(alertsAfterDismiss.getResponse().getContentAsString()).doesNotContain("FIN-CORE-4");

        // Updating dueDate to another past date by Manager automatically resurfaces the alert,
        // while Member attempting to modify dueDate or assignees receives 403 Forbidden
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        LocalDate newOverdueDate = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        mockMvc.perform(put("/api/tasks/{taskId}", yashOverdueTask.getId())
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "URGENT",
                                  "status": "IN_PROGRESS",
                                  "dueDate": "%s"
                                }
                                """.formatted(yashOverdueTask.getTitle(), newOverdueDate)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only managers can assign tasks or modify due dates"));

        mockMvc.perform(put("/api/tasks/{taskId}", yashOverdueTask.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "priority": "URGENT",
                                  "status": "IN_PROGRESS",
                                  "dueDate": "%s"
                                }
                                """.formatted(yashOverdueTask.getTitle(), newOverdueDate)))
                .andExpect(status().isOk());

        MvcResult alertsAfterDateChange = mockMvc.perform(get("/api/alerts")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(alertsAfterDateChange.getResponse().getContentAsString()).contains("FIN-CORE-4");
    }

    @Test
    void managerHasFullAccessAcrossProjectsWithoutBeingProjectMember() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        User manager = userRepository.findByEmailIgnoreCase("abhay@pulsegrid.io").orElseThrow();
        User yash = userRepository.findByEmailIgnoreCase("yash@pulsegrid.io").orElseThrow();
        User aaditya = userRepository.findByEmailIgnoreCase("aaditya@pulsegrid.io").orElseThrow();

        // Seeded projects include abhay@pulsegrid.io in project_members as a safety net
        mockMvc.perform(get("/api/projects")
                        .param("includeArchived", "true")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        // Create a project owned by Yash so Manager is NOT in project_members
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
                                """.formatted(yash.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].userId").value(yash.getId().toString()))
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
                                """.formatted(yash.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Manager Bypass Updated"));

        mockMvc.perform(post("/api/projects/{id}/members", projectId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """.formatted(aaditya.getId())))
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
                                """.formatted(manager.getId(), yash.getId())))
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
                                """.formatted(aaditya.getId())))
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

        mockMvc.perform(delete("/api/projects/{id}/members/{userId}", projectId, aaditya.getId())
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
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        String yashToken = login("yash@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        User yash = userRepository.findByEmailIgnoreCase("yash@pulsegrid.io").orElseThrow();
        User aaditya = userRepository.findByEmailIgnoreCase("aaditya@pulsegrid.io").orElseThrow();

        // Manager creates a task assigned to Yash -> actor MUST be Abhay Chauhan, never Yash Gupta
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
                                """.formatted(LocalDate.now(ZoneOffset.UTC), yash.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(readJson(createdRes).get("id").asText());

        // Timeline must show Abhay Chauhan created and assigned Yash Gupta
        mockMvc.perform(get("/api/tasks/{taskId}/timeline", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$[0].actor.fullName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$[0].actorName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$[1].eventType").value("ASSIGNED"))
                .andExpect(jsonPath("$[1].actor.fullName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$[1].actorName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$[1].newValue").value("Yash Gupta"));

        // Member cannot reassign or change dueDate (403 Forbidden with exact message)
        mockMvc.perform(put("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Audit attribution verification",
                                  "priority": "HIGH",
                                  "dueDate": "%s",
                                  "status": "BACKLOG",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(LocalDate.now(ZoneOffset.UTC), aaditya.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only managers can assign tasks or modify due dates"));

        mockMvc.perform(post("/api/tasks/bulk")
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "taskIds": ["%s"],
                                  "action": "ASSIGN_USER",
                                  "userId": "%s"
                                }
                                """.formatted(taskId, aaditya.getId())))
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
                            .header("Authorization", bearer(yashToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "title": "Audit attribution verification",
                                      "priority": "HIGH",
                                      "dueDate": "%s",
                                      "status": "%s",
                                      "assigneeIds": ["%s"]
                                    }
                                    """.formatted(sameDueDate, next.name(), yash.getId())))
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
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Audit attribution verification",
                                  "priority": "HIGH",
                                  "dueDate": "%s",
                                  "status": "IN_PROGRESS",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(sameDueDate, yash.getId())))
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

    @Test
    void commentMentionsAreParsedDeduplicatedExposedInAlertsAndDismissible() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        String yashToken = login("yash@pulsegrid.io", "Member@123");
        String aditiToken = login("aditi@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        User yash = userRepository.findByEmailIgnoreCase("yash@pulsegrid.io").orElseThrow();
        User aditi = userRepository.findByEmailIgnoreCase("aditi@pulsegrid.io").orElseThrow();
        UUID taskId = createTaskAs(managerToken, finCore.getId(), "Mention alert verification");

        // Comment mentions Yash twice (@Full Name + @FirstName), Aditi (@email), author Abhay (excluded),
        // and Vishu (not a member of FIN-CORE -> excluded)
        MvcResult commentRes = mockMvc.perform(post("/api/tasks/{taskId}/comments", taskId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "commentText": "Please review @Yash Gupta and @aditi@pulsegrid.io; ping @yash @Abhay Chauhan @Vishu Srivastava"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mentions.length()").value(2))
                .andExpect(jsonPath("$.mentions[0].userId").value(yash.getId().toString()))
                .andExpect(jsonPath("$.mentions[0].name").value("Yash Gupta"))
                .andExpect(jsonPath("$.mentions[1].userId").value(aditi.getId().toString()))
                .andExpect(jsonPath("$.mentions[1].name").value("Aditi Yadav"))
                .andReturn();
        UUID commentId = UUID.fromString(readJson(commentRes).get("id").asText());

        // Timeline preserves mentions on the comment entry
        mockMvc.perform(get("/api/tasks/{taskId}/timeline", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].mentions.length()".formatted(commentId)).value(2));

        // Unread mention appears alongside overdue alerts in GET /api/alerts and GET /api/alerts/mentions
        MvcResult yashAlerts = mockMvc.perform(get("/api/alerts")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myAlerts").isArray())
                .andExpect(jsonPath("$.teamAlerts").isArray())
                .andExpect(jsonPath("$.mentions[0].taskId").value(taskId.toString()))
                .andExpect(jsonPath("$.unreadMentionCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andReturn();

        String yashMentionId = readJson(yashAlerts).get("mentions").get(0).get("mentionId").asText();

        mockMvc.perform(get("/api/alerts/mentions")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mentionId").value(yashMentionId));

        // Another user cannot dismiss Yash's mention
        mockMvc.perform(post("/api/alerts/mentions/{mentionId}/dismiss", yashMentionId)
                        .header("Authorization", bearer(aditiToken)))
                .andExpect(status().isForbidden());

        // Yash dismisses his mention
        mockMvc.perform(post("/api/alerts/mentions/{mentionId}/dismiss", yashMentionId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mentionId").value(yashMentionId))
                .andExpect(jsonPath("$.dismissed").value(true));

        // Dismissed mention no longer appears in GET /api/alerts/mentions
        MvcResult afterDismiss = mockMvc.perform(get("/api/alerts/mentions")
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(afterDismiss.getResponse().getContentAsString()).doesNotContain(yashMentionId);

        mockMvc.perform(delete("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void timeTrackingLogsHoursUpdatesTaskTotalAppendsAuditEntryAndEnforcesRbac() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        String yashToken = login("yash@pulsegrid.io", "Member@123");

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        Task zepTask = taskRepository.findByTaskKeyIgnoreCase("ZEP-LOG-4").orElseThrow();
        UUID taskId = createTaskAs(managerToken, finCore.getId(), "Time tracking verification");

        // Task initially exposes totalLoggedHours = 0
        mockMvc.perform(get("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLoggedHours").value(0));

        // Project boundary RBAC blocks non-member from reading or logging time on ZEP-LOG task
        mockMvc.perform(get("/api/tasks/{taskId}/time-entries", zepTask.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", zepTask.getId())
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 1.0, "note": "Unauthorized attempt"}
                                """))
                .andExpect(status().isForbidden());

        // Validation rejects hours <= 0 or > 24
        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", taskId)
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 0, "note": "Invalid zero"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", taskId)
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 24.5, "note": "Exceeds max"}
                                """))
                .andExpect(status().isBadRequest());

        // Yash logs 1.5h, then Abhay logs 2h
        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", taskId)
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 1.5, "note": "Schema review"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entry.userName").value("Yash Gupta"))
                .andExpect(jsonPath("$.entry.hours").value(1.5))
                .andExpect(jsonPath("$.entry.note").value("Schema review"))
                .andExpect(jsonPath("$.totalHours").value(1.5));

        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", taskId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 2}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entry.userName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$.entry.hours").value(2))
                .andExpect(jsonPath("$.totalHours").value(3.5));

        // Chronological time entries and aggregate totalHours
        mockMvc.perform(get("/api/tasks/{taskId}/time-entries", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].userName").value("Yash Gupta"))
                .andExpect(jsonPath("$.entries[1].userName").value("Abhay Chauhan"))
                .andExpect(jsonPath("$.totalHours").value(3.5));

        // Task detail and project task list reflect totalLoggedHours = 3.5
        mockMvc.perform(get("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLoggedHours").value(3.5));

        mockMvc.perform(get("/api/projects/{projectId}/tasks", finCore.getId())
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].totalLoggedHours".formatted(taskId)).value(3.5));

        // Immutable audit log captures "{userName} logged {hours}h"
        MvcResult timelineResult = mockMvc.perform(get("/api/tasks/{taskId}/timeline", taskId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(timelineResult.getResponse().getContentAsString())
                .contains("Yash Gupta logged 1.5h", "Abhay Chauhan logged 2h");

        mockMvc.perform(delete("/api/tasks/{taskId}", taskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsMultiHopCircularDependencyChain() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();

        UUID taskA = createTaskAs(managerToken, finCore.getId(), "Chain Task A");
        UUID taskB = createTaskAs(managerToken, finCore.getId(), "Chain Task B");
        UUID taskC = createTaskAs(managerToken, finCore.getId(), "Chain Task C");

        // Create 2-hop chain: A blocked by B, B blocked by C
        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", taskA, taskB)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", taskB, taskC)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Closing the 3-hop cycle (C blocked by A -> C -> A -> B -> C) must be rejected with 400 Bad Request
        mockMvc.perform(post("/api/tasks/{taskId}/blockers/{blockingTaskId}", taskC, taskA)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Circular dependency")));

        mockMvc.perform(delete("/api/tasks/{taskId}", taskA)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/{taskId}", taskB)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/{taskId}", taskC)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void managerCanProvisionUsersDuplicateReturns409AndMemberReceives403() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        String memberToken = login("yash@pulsegrid.io", "Member@123");

        // Member is forbidden from provisioning users or reading manager team overview
        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(memberToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unauthorized User",
                                  "email": "unauth@pulsegrid.io",
                                  "password": "Password@123",
                                  "role": "MEMBER"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/team")
                        .header("Authorization", bearer(memberToken)))
                .andExpect(status().isForbidden());

        // Short password is rejected with 400 Bad Request
        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Short Pass",
                                  "email": "short@pulsegrid.io",
                                  "password": "123",
                                  "role": "MEMBER"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Manager provisions a new member (returns 201 Created; SMTP unconfigured in test profile -> emailSent=false)
        MvcResult createdUserRes = mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ria Sharma",
                                  "email": "Ria@PulseGrid.io",
                                  "password": "Pulse@7391",
                                  "role": "MEMBER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ria Sharma"))
                .andExpect(jsonPath("$.email").value("ria@pulsegrid.io"))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.emailSent").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn();

        UUID createdUserId = UUID.fromString(readJson(createdUserRes).get("id").asText());

        // Newly provisioned user can sign in immediately
        login("ria@pulsegrid.io", "Pulse@7391");

        // Duplicate email (case-insensitive) returns 409 Conflict
        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ria Duplicate",
                                  "email": "ria@pulsegrid.io",
                                  "password": "Pulse@7391",
                                  "role": "MEMBER"
                                }
                                """))
                .andExpect(status().isConflict());

        // Manager can fetch /api/users/team overview
        mockMvc.perform(get("/api/users/team")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));

        // Clean up created user so other tests see the exact 6 seeded accounts
        userRepository.deleteById(createdUserId);
    }

    @Test
    void managerCanCreateWithProjectsEditRosterCascadeUnassignAndDeleteUserSafely() throws Exception {
        String managerToken = login("abhay@pulsegrid.io", "Manager@123");
        String yashToken = login("yash@pulsegrid.io", "Member@123");
        User manager = userRepository.findByEmailIgnoreCase("abhay@pulsegrid.io").orElseThrow();

        Project finCore = projectRepository.findByProjectKeyIgnoreCase("FIN-CORE").orElseThrow();
        Project zepLog = projectRepository.findByProjectKeyIgnoreCase("ZEP-LOG").orElseThrow();
        Project medSync = projectRepository.findByProjectKeyIgnoreCase("MED-SYNC").orElseThrow();

        // Create member directly assigned to FIN-CORE and ZEP-LOG
        MvcResult createRes = mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Kabir Nair",
                                  "email": "kabir.new@pulsegrid.io",
                                  "password": "Password@123",
                                  "role": "MEMBER",
                                  "projectIds": ["%s", "%s"]
                                }
                                """.formatted(finCore.getId(), zepLog.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignedProjectKeys.length()").value(2))
                .andReturn();

        UUID newUserId = UUID.fromString(readJson(createRes).get("id").asText());

        // Member is immediately assignable to a task in FIN-CORE
        MvcResult finTaskRes = mockMvc.perform(post("/api/projects/{id}/tasks", finCore.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Onboarding roster check",
                                  "priority": "HIGH",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(newUserId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignees[0].id").value(newUserId.toString()))
                .andReturn();
        UUID finTaskId = UUID.fromString(readJson(finTaskRes).get("id").asText());

        // Member logs time & posts comment (creating TaskActivityLog + TaskTimeEntry rows owned by newUserId)
        String newUserToken = login("kabir.new@pulsegrid.io", "Password@123");
        mockMvc.perform(post("/api/tasks/{taskId}/time-entries", finTaskId)
                        .header("Authorization", bearer(newUserToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hours": 1.0, "note": "Initial setup"}
                                """))
                .andExpect(status().isCreated());

        // Member cannot call PUT or DELETE /api/users/{id}
        mockMvc.perform(put("/api/users/{id}", newUserId)
                        .header("Authorization", bearer(yashToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Blocked", "role": "MEMBER", "projectIds": []}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/users/{id}", newUserId)
                        .header("Authorization", bearer(yashToken)))
                .andExpect(status().isForbidden());

        // Manager cannot demote or delete own account
        mockMvc.perform(put("/api/users/{id}", manager.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Abhay Chauhan", "role": "MEMBER"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/users/{id}", manager.getId())
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot delete your own manager account"));

        // Manager updates user name/role and swaps projects: drops FIN-CORE, keeps ZEP-LOG, adds MED-SYNC
        mockMvc.perform(put("/api/users/{id}", newUserId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Kabir Nair Lead",
                                  "role": "MANAGER",
                                  "projectIds": ["%s", "%s"]
                                }
                                """.formatted(zepLog.getId(), medSync.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Kabir Nair Lead"))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.assignedProjectCount").value(2));

        // Dropping FIN-CORE automatically unassigned Kabir from FIN-CORE task and wrote UNASSIGNED log
        mockMvc.perform(get("/api/tasks/{taskId}", finTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignees.length()").value(0));

        MvcResult timelineAfterSwap = mockMvc.perform(get("/api/tasks/{taskId}/timeline", finTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(timelineAfterSwap.getResponse().getContentAsString()).contains("UNASSIGNED");

        // Assign Kabir to a MED-SYNC task, then delete user and verify clean cascade without FK errors
        MvcResult medTaskRes = mockMvc.perform(post("/api/projects/{id}/tasks", medSync.getId())
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Deletion cascade check",
                                  "priority": "MEDIUM",
                                  "assigneeIds": ["%s"]
                                }
                                """.formatted(newUserId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID medTaskId = UUID.fromString(readJson(medTaskRes).get("id").asText());

        mockMvc.perform(delete("/api/users/{id}", newUserId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());

        assertThat(userRepository.existsById(newUserId)).isFalse();

        // MED-SYNC task remains intact with 0 assignees and preserved timeline
        mockMvc.perform(get("/api/tasks/{taskId}", medTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignees.length()").value(0));

        // Clean up temporary test tasks
        mockMvc.perform(delete("/api/tasks/{taskId}", finTaskId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/{taskId}", medTaskId)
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
