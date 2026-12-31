package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import java.util.Set;

/** One thing the agent may do for the profile of its session. Reads data or prepares a draft; never saves. */
public interface AgentTool {

    AgentToolName name();

    /** Consent the user must have given before this tool is even offered. */
    Set<AiChatDataCategory> requires();

    /** Whether the tool only makes sense once a reviewed prescription is attached to the session. */
    default boolean needsPrescription() {
        return false;
    }

    /** Throws {@link InvalidToolArgumentsException} when the model has to correct its arguments. */
    AgentToolResult run(AgentToolContext context, AgentArguments arguments);
}
