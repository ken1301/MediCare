package com.medicare.backend.features.careagent.agent.tool;

import java.util.List;
import java.util.Map;

/**
 * {@code data} goes to the model; {@code plainSummary} is shown to the user if the turn ends early;
 * {@code doses} are the only amounts the final answer may repeat.
 */
public record AgentToolResult(boolean ok, Object data, String plainSummary, List<MedicineDose> doses) {

    public static final String INVALID_ARGUMENTS = "INVALID_ARGUMENTS";
    public static final String TOOL_NOT_ALLOWED = "TOOL_NOT_ALLOWED";
    public static final String NO_PRESCRIPTION = "NO_PRESCRIPTION";
    public static final String PRESCRIPTION_ALREADY_SAVED = "PRESCRIPTION_ALREADY_SAVED";
    public static final String NOT_AVAILABLE = "NOT_AVAILABLE";

    public record MedicineDose(String medicineName, String doseText) {
    }

    static AgentToolResult of(Object data, String plainSummary, List<MedicineDose> doses) {
        return new AgentToolResult(true, data, plainSummary, doses.stream().distinct().toList());
    }

    public static AgentToolResult error(String code, String hint) {
        return new AgentToolResult(false, Map.of("code", code, "hint", hint), null, List.of());
    }

    public boolean invalidArguments() {
        return !ok && data instanceof Map<?, ?> error && INVALID_ARGUMENTS.equals(error.get("code"));
    }
}
