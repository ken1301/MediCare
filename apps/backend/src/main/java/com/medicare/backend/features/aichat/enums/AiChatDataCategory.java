package com.medicare.backend.features.aichat.enums;

public enum AiChatDataCategory {
    BASIC_HEALTH,
    MEDICATION_SCHEDULE,
    VACCINATION_SCHEDULE,
    GROWTH_RECORD,
    /** Only for {@link AiChatConsentPurpose#AI_AGENT_ASSIST}. */
    MEDICATION_LOG,
    /** Only for {@link AiChatConsentPurpose#AI_AGENT_ASSIST}. */
    DOCTOR_AVAILABILITY
}
