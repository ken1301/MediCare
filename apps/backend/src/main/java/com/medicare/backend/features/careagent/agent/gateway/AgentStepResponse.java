package com.medicare.backend.features.careagent.agent.gateway;

import java.util.List;
import java.util.Map;

/** Exactly one step: a tool call, or the final answer. */
public record AgentStepResponse(
        String type,
        String tool,
        Map<String, Object> arguments,
        String reply,
        List<String> followUpQuestions,
        Boolean needsDoctor,
        Boolean needsEmergency) {

    public boolean wantsTool() {
        return "tool".equals(type);
    }
}
