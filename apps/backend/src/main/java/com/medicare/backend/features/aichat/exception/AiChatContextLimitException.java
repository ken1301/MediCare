package com.medicare.backend.features.aichat.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class AiChatContextLimitException extends RuntimeException {

    public AiChatContextLimitException() {
        super("Authorized profile context exceeds the safe processing limit");
    }
}
