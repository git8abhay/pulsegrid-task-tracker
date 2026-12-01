package com.pulsegrid.exception;

/**
 * Raised when an operation violates a domain invariant or business rule.
 */
public class DomainRuleException extends RuntimeException {

    public DomainRuleException(String message) {
        super(message);
    }
}
