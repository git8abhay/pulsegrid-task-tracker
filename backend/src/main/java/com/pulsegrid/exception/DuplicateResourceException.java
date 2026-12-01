package com.pulsegrid.exception;

/**
 * Raised when creating a resource that conflicts with an existing unique identifier.
 */
public class DuplicateResourceException extends DomainRuleException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
