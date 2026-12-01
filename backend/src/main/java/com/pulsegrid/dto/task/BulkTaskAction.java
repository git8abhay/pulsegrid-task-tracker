package com.pulsegrid.dto.task;

/**
 * Supported bulk task mutation actions.
 */
public enum BulkTaskAction {
    CHANGE_STATUS,
    ASSIGN_USER,
    UNASSIGN_USER,
    SET_DUE_DATE
}
