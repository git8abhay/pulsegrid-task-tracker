package com.pulsegrid.controller;

import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.common.PagedResponse;
import com.pulsegrid.dto.task.BulkTaskRequest;
import com.pulsegrid.dto.task.BulkTaskResponse;
import com.pulsegrid.dto.task.CreateCommentRequest;
import com.pulsegrid.dto.task.CreateTaskRequest;
import com.pulsegrid.dto.task.CreateTimeEntryResponse;
import com.pulsegrid.dto.task.LogTimeEntryRequest;
import com.pulsegrid.dto.task.TaskActivityLogDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.TaskFilterCriteria;
import com.pulsegrid.dto.task.TaskTimeEntriesResponse;
import com.pulsegrid.dto.task.UpdateTaskRequest;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.BulkTaskService;
import com.pulsegrid.service.TaskSearchService;
import com.pulsegrid.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.List;
import java.util.UUID;

/**
 * HTTP endpoints for project-scoped task creation, validated updates, deletion,
 * and append-only audit timeline / comments.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;
    private final TaskSearchService taskSearchService;
    private final BulkTaskService bulkTaskService;

    @GetMapping("/tasks")
    public ResponseEntity<PagedResponse<TaskDto>> searchTasks(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        TaskFilterCriteria filter = new TaskFilterCriteria(
                search, projectId, status, assigneeId, priority, overdue, sortBy, sortDir
        );
        return ResponseEntity.ok(taskSearchService.searchTasks(filter, page, size, principal));
    }

    @GetMapping("/tasks/my")
    public ResponseEntity<List<TaskDto>> getMyTasks(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(taskSearchService.getMyTasks(principal.getId()));
    }

    @PostMapping("/tasks/bulk")
    public ResponseEntity<BulkTaskResponse> bulkUpdateTasks(
            @Valid @RequestBody BulkTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(bulkTaskService.executeBulk(request, principal));
    }

    @GetMapping("/tasks/export.csv")
    public ResponseEntity<StreamingResponseBody> exportCsv(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        TaskFilterCriteria filter = new TaskFilterCriteria(
                search, projectId, status, assigneeId, priority, overdue, sortBy, sortDir
        );
        StreamingResponseBody stream = outputStream ->
                taskSearchService.writeTasksCsv(filter, principal, outputStream);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tasks-export.csv\"")
                .body(stream);
    }

    @GetMapping("/projects/{projectId}/tasks")
    @PreAuthorize("@projectGuard.canAccessProject(#projectId, authentication)")
    public ResponseEntity<List<TaskDto>> listProjectTasks(@PathVariable UUID projectId) {
        return ResponseEntity.ok(taskService.listTasksByProject(projectId));
    }

    @PostMapping("/projects/{projectId}/tasks")
    @PreAuthorize("@projectGuard.canAccessProject(#projectId, authentication)")
    public ResponseEntity<TaskDto> createTask(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.createTask(projectId, request, principal.getId()));
    }

    @GetMapping("/tasks/{taskId}")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<TaskDto> getTask(@PathVariable UUID taskId) {
        return ResponseEntity.ok(taskService.getTask(taskId));
    }

    @PutMapping("/tasks/{taskId}")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<TaskDto> updateTask(
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(taskService.updateTask(taskId, request, principal.getId()));
    }

    @DeleteMapping("/tasks/{taskId}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<Void> deleteTask(@PathVariable UUID taskId) {
        taskService.deleteTask(taskId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tasks/{taskId}/timeline")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<List<TaskActivityLogDto>> getTimeline(@PathVariable UUID taskId) {
        return ResponseEntity.ok(taskService.getTimeline(taskId));
    }

    @PostMapping("/tasks/{taskId}/comments")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<TaskActivityLogDto> addComment(
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.addComment(taskId, request.commentText(), principal.getId()));
    }

    @GetMapping("/tasks/{taskId}/time-entries")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<TaskTimeEntriesResponse> getTimeEntries(@PathVariable UUID taskId) {
        return ResponseEntity.ok(taskService.getTimeEntries(taskId));
    }

    @PostMapping("/tasks/{taskId}/time-entries")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<CreateTimeEntryResponse> logTimeEntry(
            @PathVariable UUID taskId,
            @Valid @RequestBody LogTimeEntryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.logTimeEntry(taskId, request, principal.getId()));
    }
}
