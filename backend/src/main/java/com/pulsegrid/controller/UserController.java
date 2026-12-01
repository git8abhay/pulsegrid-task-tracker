package com.pulsegrid.controller;

import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only user directory endpoint for project membership and task assignment selectors.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    public ResponseEntity<List<UserSummaryDto>> listUsers() {
        return ResponseEntity.ok(userService.listUsers());
    }
}
