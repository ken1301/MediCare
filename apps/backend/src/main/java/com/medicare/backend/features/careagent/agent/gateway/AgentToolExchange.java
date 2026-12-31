package com.medicare.backend.features.careagent.agent.gateway;

import java.util.Map;

/** One tool call already made in this turn, as the model sees it. */
public record AgentToolExchange(String tool, Map<String, Object> arguments, boolean ok, Object data) {
}
