package com.medicare.backend.features.aichat.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Safety block of a chat.v2 answer. The two optional flags tell the app that the
 * backend hid personal numbers in the question or replaced unsafe sentences in the answer.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatV2SafetyResponse(
        boolean needsDoctor,
        boolean needsEmergency,
        String disclaimer,
        Boolean inputRedacted,
        Boolean outputFiltered) {

    public ChatV2SafetyResponse(boolean needsDoctor, boolean needsEmergency, String disclaimer) {
        this(needsDoctor, needsEmergency, disclaimer, null, null);
    }

    public ChatV2SafetyResponse withInputRedacted() {
        return new ChatV2SafetyResponse(needsDoctor, needsEmergency, disclaimer, Boolean.TRUE, outputFiltered);
    }

    public ChatV2SafetyResponse withOutputFiltered() {
        return new ChatV2SafetyResponse(needsDoctor, needsEmergency, disclaimer, inputRedacted, Boolean.TRUE);
    }

    /** Keeps the optional flags when a later step rebuilds the safety block. */
    public ChatV2SafetyResponse withDecision(boolean doctor, boolean emergency) {
        return new ChatV2SafetyResponse(doctor, emergency, disclaimer, inputRedacted, outputFiltered);
    }
}
