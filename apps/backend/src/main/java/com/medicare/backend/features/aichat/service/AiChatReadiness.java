package com.medicare.backend.features.aichat.service;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Whether text may be sent to the AI provider at all. Shared by the chat and the care agent. */
@Component
public class AiChatReadiness {

    @Value("${app.features.ai-chat-enabled:false}")
    private boolean aiChatEnabled;

    @Value("${app.ai.chat.v2-compatible:false}")
    private boolean pythonChatV2Compatible;

    @Value("${app.ai.chat.disclosures-approved:false}")
    private boolean disclosuresApproved;

    @Value("${app.ai.chat.provider:}")
    private String provider;

    @Value("${app.ai.chat.region:}")
    private String region;

    @Value("${app.ai.chat.retention:}")
    private String retention;

    @Value("${app.ai.chat.privacy-policy-url:}")
    private String privacyPolicyUrl;

    /** Every switch defaults to off; the prod profile pins them off as well. */
    public boolean isReady() {
        return aiChatEnabled
                && pythonChatV2Compatible
                && disclosuresApproved
                && hasApprovedDisclosureConfiguration();
    }

    public String provider() {
        return provider.trim();
    }

    public String region() {
        return region.trim();
    }

    public String retention() {
        return retention.trim();
    }

    public String privacyPolicyUrl() {
        return privacyPolicyUrl.trim();
    }

    private boolean hasApprovedDisclosureConfiguration() {
        if (isBlank(provider) || isBlank(region) || isBlank(retention) || isBlank(privacyPolicyUrl)) {
            return false;
        }
        try {
            URI uri = URI.create(privacyPolicyUrl.trim());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException invalidUrl) {
            return false;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
