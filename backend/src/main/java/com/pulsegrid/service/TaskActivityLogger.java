package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.dto.task.TaskTimeEntryDto;
import com.pulsegrid.repository.TaskActivityLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Records granular, append-only audit log entries for task mutations and comments.
 */
@Component
@RequiredArgsConstructor
public class TaskActivityLogger {

    private final TaskActivityLogRepository activityLogRepository;

    public void logCreated(Task task, User actor) {
        saveEntry(task, actor, ActivityEventType.CREATED, null, null, task.getTitle(), null);
    }

    public void logFieldChangeIfDifferent(Task task, User actor, String fieldName, String oldValue, String newValue) {
        if (Objects.equals(oldValue, newValue)) {
            return;
        }
        saveEntry(task, actor, ActivityEventType.FIELD_CHANGED, fieldName, oldValue, newValue, null);
    }

    public void logStatusChange(Task task, User actor, String oldStatus, String newStatus) {
        if (Objects.equals(oldStatus, newStatus)) {
            return;
        }
        saveEntry(task, actor, ActivityEventType.STATUS_CHANGED, "status", oldStatus, newStatus, null);
    }

    public void logAssigned(Task task, User actor, User assignee) {
        saveEntry(task, actor, ActivityEventType.ASSIGNED, "assignees", null, assignee.getFullName(), null);
    }

    public void logUnassigned(Task task, User actor, User assignee) {
        saveEntry(task, actor, ActivityEventType.UNASSIGNED, "assignees", assignee.getFullName(), null, null);
    }

    public TaskActivityLog logComment(Task task, User actor, String commentText) {
        return saveEntry(task, actor, ActivityEventType.COMMENT, null, null, null, commentText);
    }

    public TaskActivityLog logTimeLogged(Task task, User actor, BigDecimal hours) {
        String formattedHours = TaskTimeEntryDto.normalizeHours(hours).toPlainString();
        String message = actor.getFullName() + " logged " + formattedHours + "h";
        return saveEntry(task, actor, ActivityEventType.COMMENT, "time_entry", null, formattedHours, message);
    }

    private TaskActivityLog saveEntry(
            Task task,
            User actor,
            ActivityEventType eventType,
            String fieldName,
            String oldValue,
            String newValue,
            String commentText
    ) {
        return activityLogRepository.save(TaskActivityLog.builder()
                .task(task)
                .actor(actor)
                .eventType(eventType)
                .fieldName(fieldName)
                .oldValue(oldValue)
                .newValue(newValue)
                .commentText(commentText)
                .build());
    }
}
