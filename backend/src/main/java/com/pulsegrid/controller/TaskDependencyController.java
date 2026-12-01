package com.pulsegrid.controller;

import com.pulsegrid.dto.task.TaskBlockerDto;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.TaskDependencyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * HTTP endpoints for managing blocking task dependencies within a project.
 */
@RestController
@RequestMapping("/api/tasks/{taskId}/blockers")
@RequiredArgsConstructor
public class TaskDependencyController {

    private final TaskDependencyService taskDependencyService;

    @PostMapping("/{blockingTaskId}")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<List<TaskBlockerDto>> addBlocker(
            @PathVariable UUID taskId,
            @PathVariable UUID blockingTaskId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(taskDependencyService.addBlocker(taskId, blockingTaskId, principal.getId()));
    }

    @DeleteMapping("/{blockingTaskId}")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<List<TaskBlockerDto>> removeBlocker(
            @PathVariable UUID taskId,
            @PathVariable UUID blockingTaskId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(taskDependencyService.removeBlocker(taskId, blockingTaskId, principal.getId()));
    }
}
