package com.pulsegrid.controller;

import com.pulsegrid.dto.project.AddProjectMemberRequest;
import com.pulsegrid.dto.project.CreateProjectRequest;
import com.pulsegrid.dto.project.ProjectDetailDto;
import com.pulsegrid.dto.project.ProjectSummaryDto;
import com.pulsegrid.dto.project.UpdateProjectRequest;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * HTTP endpoints for project administration, visibility-scoped queries, and membership updates.
 */
@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping
    public ResponseEntity<List<ProjectSummaryDto>> listProjects(
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.listProjects(principal, includeArchived));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@projectGuard.canAccessProject(#id, authentication)")
    public ResponseEntity<ProjectDetailDto> getProject(@PathVariable UUID id) {
        return ResponseEntity.ok(projectService.getProject(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> createProject(
            @Valid @RequestBody CreateProjectRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProject(request, principal.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> updateProject(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProjectRequest request
    ) {
        return ResponseEntity.ok(projectService.updateProject(id, request));
    }

    @PatchMapping("/{id}/archive")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> archiveProject(@PathVariable UUID id) {
        return ResponseEntity.ok(projectService.archiveProject(id));
    }

    @PatchMapping("/{id}/restore")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> restoreProject(@PathVariable UUID id) {
        return ResponseEntity.ok(projectService.restoreProject(id));
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> addMember(
            @PathVariable UUID id,
            @Valid @RequestBody AddProjectMemberRequest request
    ) {
        return ResponseEntity.ok(projectService.addMember(id, request.userId()));
    }

    @DeleteMapping("/{id}/members/{userId}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ProjectDetailDto> removeMember(
            @PathVariable UUID id,
            @PathVariable UUID userId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.removeMember(id, userId, principal.getId()));
    }
}
