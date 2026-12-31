package com.medicare.backend.features.careagent.agent.run;

/** What ran and how it went. Arguments and results are never stored. */
public record AgentRunStep(String tool, String outcome, long millis) {}
