package com.medicare.backend.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

class ProductionRuntimeSafetyPolicyTest {

    @Test
    void productionProfileOverridesEnvironmentAttemptsToEnableSchemaMutationAndDeferredFeatures() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        environment.getPropertySources().addFirst(new MapPropertySource("unsafe-environment", Map.of(
                "spring.flyway.enabled", true,
                "spring.flyway.baseline-on-migrate", true,
                "spring.jpa.hibernate.ddl-auto", "update",
                "app.features.ai-chat-enabled", true,
                "app.features.ocr-enabled", true,
                "app.features.care-agent-enabled", true,
                "app.ocr.enabled", true)));

        ProductionRuntimeSafetyPolicy.apply(environment);

        assertFalse(environment.getProperty("spring.flyway.enabled", Boolean.class));
        assertFalse(environment.getProperty("spring.flyway.baseline-on-migrate", Boolean.class));
        assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertFalse(environment.getProperty("app.features.ai-chat-enabled", Boolean.class));
        assertFalse(environment.getProperty("app.features.ocr-enabled", Boolean.class));
        assertFalse(environment.getProperty("app.features.care-agent-enabled", Boolean.class));
        assertFalse(environment.getProperty("app.ocr.enabled", Boolean.class));
    }

    @Test
    void nonProductionProfilesKeepTheirExplicitLocalFeatureConfiguration() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        environment.getPropertySources().addFirst(new MapPropertySource("local-test", Map.of(
                "app.features.ai-chat-enabled", true,
                "app.features.ocr-enabled", true,
                "app.features.care-agent-enabled", true,
                "app.ocr.enabled", true)));

        ProductionRuntimeSafetyPolicy.apply(environment);

        assertTrue(environment.getProperty("app.features.ai-chat-enabled", Boolean.class));
        assertTrue(environment.getProperty("app.features.ocr-enabled", Boolean.class));
        assertTrue(environment.getProperty("app.features.care-agent-enabled", Boolean.class));
        assertTrue(environment.getProperty("app.ocr.enabled", Boolean.class));
    }
}
