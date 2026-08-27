package com.medicare.backend.core.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when request data is invalid or malformed.
 * Returns HTTP 400.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class BadRequestException extends RuntimeException {

    private final boolean exposeMessage;

    public BadRequestException(String message) {
        this(message, true);
    }

    private BadRequestException(String message, boolean exposeMessage) {
        super(message);
        this.exposeMessage = exposeMessage;
    }

    /**
     * Creates a request error whose diagnostic detail must stay server-side.
     */
    public static BadRequestException internal(String message) {
        return new BadRequestException(message, false);
    }

    public boolean isMessageExposed() {
        return exposeMessage;
    }
}
