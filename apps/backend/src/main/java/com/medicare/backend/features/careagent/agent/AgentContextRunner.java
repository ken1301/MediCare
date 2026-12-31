package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.enums.FamilyRole;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Runs work on a pool thread as the user and family of the current request, and leaves nothing behind. */
@Component
public class AgentContextRunner {

    private final Executor executor;

    public AgentContextRunner(@Qualifier("agentRunExecutor") Executor executor) {
        this.executor = executor;
    }

    /** Throws RejectedExecutionException when every thread is busy and the queue is full. */
    public void submit(Runnable work) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Long familyId = FamilyRequestContext.getFamilyId();
        FamilyRole role = FamilyRequestContext.getRole();
        executor.execute(() -> {
            try {
                // A new context: the request's own one is cleared while this is still running.
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
                FamilyRequestContext.set(familyId, role);
                work.run();
            } finally {
                SecurityContextHolder.clearContext();
                FamilyRequestContext.clear();
            }
        });
    }
}
