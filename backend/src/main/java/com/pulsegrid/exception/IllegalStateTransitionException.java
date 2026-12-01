package com.pulsegrid.exception;

/**
 * Raised when a task status move violates the enforced lifecycle state machine or blocker rules.
 */
public class IllegalStateTransitionException extends DomainRuleException {

    public IllegalStateTransitionException(String message) {
        super(message);
    }
}
