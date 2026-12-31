package com.medicare.backend.features.careagent;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** One switch for every care agent endpoint; off means they behave as if they did not exist. */
@Component
public class CareAgentFeature {

    private final boolean enabled;

    public CareAgentFeature(@Value("${app.features.care-agent-enabled:false}") boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void requireEnabled() {
        if (!enabled) {
            throw new ResourceNotFoundException("Tính năng này chưa được bật.");
        }
    }
}
