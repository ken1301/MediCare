package com.medicare.backend.features.careagent.agent.run;

import java.util.List;

/** Everything about the answer except its text, which is a chat message. */
public record AgentRunResult(
        List<String> followUpQuestions,
        boolean needsDoctor,
        boolean needsEmergency,
        boolean incomplete,
        List<Long> draftIds) {}
