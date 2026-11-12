package com.medicare.backend.features.aichat.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class AiChatContextMismatchException extends RuntimeException {

    public AiChatContextMismatchException() {
        super("Chat context does not match this session");
    }
}
