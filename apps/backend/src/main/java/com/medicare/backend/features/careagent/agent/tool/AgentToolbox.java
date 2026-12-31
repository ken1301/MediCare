package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The only way to run a tool: allowlist, consent and write access are checked again on every call. */
@Component
public class AgentToolbox {

    private final Map<AgentToolName, AgentTool> tools = new EnumMap<>(AgentToolName.class);
    private final FamilySecurityUtil familySecurityUtil;

    public AgentToolbox(List<AgentTool> tools, FamilySecurityUtil familySecurityUtil) {
        tools.forEach(tool -> this.tools.put(tool.name(), tool));
        this.familySecurityUtil = familySecurityUtil;
    }

    public List<AgentToolName> availableFor(AgentToolContext context) {
        return Arrays.stream(AgentToolName.values())
                .filter(name -> tools.containsKey(name) && consented(tools.get(name), context))
                .filter(name -> !tools.get(name).needsPrescription() || context.prescriptionDraftId() != null)
                .toList();
    }

    /** Losing access to the profile is not a tool error: AccessDeniedException ends the turn. */
    public AgentToolResult run(AgentToolContext context, String wireName, Map<String, Object> arguments) {
        familySecurityUtil.checkCanWriteHealthProfile(context.profileId());
        AgentTool tool = AgentToolName.fromWire(wireName).map(tools::get).orElse(null);
        if (tool == null || !consented(tool, context)) {
            return AgentToolResult.error(AgentToolResult.TOOL_NOT_ALLOWED,
                    "Công cụ này không dùng được. Hãy trả lời bằng thông tin đang có.");
        }
        try {
            return tool.run(context, new AgentArguments(arguments));
        } catch (InvalidToolArgumentsException invalid) {
            return AgentToolResult.error(AgentToolResult.INVALID_ARGUMENTS, invalid.getMessage());
        } catch (BadRequestException | ResourceNotFoundException | DuplicateResourceException unavailable) {
            return AgentToolResult.error(AgentToolResult.NOT_AVAILABLE, "Không lấy được dữ liệu này.");
        }
    }

    private static boolean consented(AgentTool tool, AgentToolContext context) {
        return context.categories().containsAll(tool.requires());
    }
}
