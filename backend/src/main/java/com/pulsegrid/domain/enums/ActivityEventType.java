package com.pulsegrid.domain.enums;

/**
 * Immutable audit timeline event types recorded on a task.
 */
public enum ActivityEventType {
    CREATED,
    STATUS_CHANGED,
    FIELD_CHANGED,
    ASSIGNED,
    UNASSIGNED,
    BLOCKER_ADDED,
    BLOCKER_REMOVED,
    COMMENT
}
