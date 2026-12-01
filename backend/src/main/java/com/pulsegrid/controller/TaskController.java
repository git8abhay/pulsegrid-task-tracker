package com.pulsegrid.controller;

import com.pulsegrid.dto.task.CreateCommentRequest;
import com.pulsegrid.dto.task.CreateTaskRequest;
import com.pulsegrid.dto.task.TaskActivityLogDto;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.UpdateTaskRequest;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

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
}
