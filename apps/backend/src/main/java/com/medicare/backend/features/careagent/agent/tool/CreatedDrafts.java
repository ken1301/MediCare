package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** One turn leaves at most one pending draft of each type. */
@Component
@RequiredArgsConstructor
class CreatedDrafts {

    private final ActionDraftService drafts;

    /** The draft of this type already prepared in this turn, to be replaced; null if there is none. */
    Long earlier(AgentToolContext context, ActionDraftType type) {
        return context.createdDraftIds().stream()
                .map(drafts::get)
                .filter(draft -> draft.type() == type && draft.status() == ActionDraftStatus.PENDING)
                .map(ActionDraftResponse::id)
                .findFirst().orElse(null);
    }
}
