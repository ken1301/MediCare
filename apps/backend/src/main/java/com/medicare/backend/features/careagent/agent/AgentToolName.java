package com.medicare.backend.features.careagent.agent;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The only tools the agent may use. The wire name is the constant in lower case. */
public enum AgentToolName {
    GET_MEDICATION_SCHEDULE,
    GET_DOSE_HISTORY,
    FIND_DOCTOR_SLOTS,
    CHECK_PRESCRIPTION,
    PREPARE_MEDICATION_DRAFT,
    PREPARE_BOOKING_DRAFT;

    public String wireName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<AgentToolName> fromWire(String wireName) {
        return Arrays.stream(values()).filter(tool -> tool.wireName().equals(wireName)).findFirst();
    }
}
