package com.medicare.backend.core.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when attempting to create a resource that already exists.
 * Returns HTTP 409 Conflict.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class DuplicateResourceException extends RuntimeException {

    private boolean messageExposed;

    public DuplicateResourceException(String resourceName, String fieldName, String fieldValue) {
        super(String.format("%s already exists with %s: %s", resourceName, fieldName, fieldValue));
    }

    public DuplicateResourceException(String message) {
        super(message);
    }

    /** A conflict whose message the user should read; other messages stay server-side. */
    public static DuplicateResourceException forUser(String message) {
        DuplicateResourceException conflict = new DuplicateResourceException(message);
        conflict.messageExposed = true;
        return conflict;
    }

    public boolean isMessageExposed() {
        return messageExposed;
    }
}
