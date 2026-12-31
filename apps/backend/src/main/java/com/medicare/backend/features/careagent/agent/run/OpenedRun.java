package com.medicare.backend.features.careagent.agent.run;

import com.medicare.backend.features.aichat.entity.AiChatSession;

/** {@code replayed}: this request had already been accepted, so nothing must run again. */
public record OpenedRun(AgentRun run, AiChatSession session, boolean replayed) {}
