package com.pulsegrid.controller;

import com.pulsegrid.dto.alert.AlertsResponse;
import com.pulsegrid.dto.alert.DismissAlertResponse;
import com.pulsegrid.dto.alert.DismissMentionResponse;
import com.pulsegrid.dto.alert.MentionAlertDto;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.AlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * HTTP endpoints for active overdue alerts, unread comment @-mentions, and dismissal actions.
 */
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @GetMapping
    public ResponseEntity<AlertsResponse> getAlerts(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(alertService.getAlerts(principal));
    }

    @PostMapping("/{taskId}/dismiss")
    @PreAuthorize("@projectGuard.canAccessTask(#taskId, authentication)")
    public ResponseEntity<DismissAlertResponse> dismissAlert(
            @PathVariable UUID taskId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(alertService.dismissAlert(taskId, principal.getId()));
    }

    @GetMapping("/mentions")
    public ResponseEntity<List<MentionAlertDto>> getUnreadMentions(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(alertService.getUnreadMentions(principal));
    }

    @PostMapping("/mentions/{mentionId}/dismiss")
    public ResponseEntity<DismissMentionResponse> dismissMention(
            @PathVariable UUID mentionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(alertService.dismissMention(mentionId, principal.getId()));
    }
}
