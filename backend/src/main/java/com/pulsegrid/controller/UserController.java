package com.pulsegrid.controller;

import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.user.CreateUserRequest;
import com.pulsegrid.dto.user.CreateUserResponse;
import com.pulsegrid.dto.user.TeamMemberOverviewDto;
import com.pulsegrid.dto.user.UpdateUserRequest;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.UserService;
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
 * Staff directory and manager-only member lifecycle endpoints.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<UserSummaryDto>> listUsers() {
        return ResponseEntity.ok(userService.listUsers());
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<List<TeamMemberOverviewDto>> listTeamOverview() {
        return ResponseEntity.ok(userService.listTeamOverview());
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<CreateUserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.createUser(request, principal.getId()));
    }

    @PutMapping("/{userId}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<TeamMemberOverviewDto> updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(userService.updateUser(userId, request, principal.getId()));
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<Void> deleteUser(
            @PathVariable UUID userId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        userService.deleteUser(userId, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
