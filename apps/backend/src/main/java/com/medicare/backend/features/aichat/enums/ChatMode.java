package com.medicare.backend.features.aichat.enums;

public enum ChatMode {
    GENERAL,
    PROFILE,
    /** Care agent sessions; never accepted by /chat/send. */
    AGENT;

    public boolean needsProfile() {
        return this != GENERAL;
    }
}
