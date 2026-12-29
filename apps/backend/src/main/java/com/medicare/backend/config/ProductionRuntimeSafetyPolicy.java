package com.medicare.backend.config;

import java.util.Map;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/** Hard fail-closed overrides for production-only feature and schema mutation controls. */
public final class ProductionRuntimeSafetyPolicy {

    private static final String PROPERTY_SOURCE_NAME = "medicare-production-safety";

    private ProductionRuntimeSafetyPolicy() {}

    public static void apply(ConfigurableApplicationContext context) {
        apply(context.getEnvironment());
    }

    static void apply(ConfigurableEnvironment environment) {
        boolean production = false;
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equals(profile)) {
                production = true;
                break;
            }
        }
        if (!production) {
            return;
        }

        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            environment.getPropertySources().remove(PROPERTY_SOURCE_NAME);
        }
        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, Map.of(
                "spring.flyway.enabled", false,
                "spring.flyway.baseline-on-migrate", false,
                "spring.jpa.hibernate.ddl-auto", "validate",
                "app.features.ai-chat-enabled", false,
                "app.features.ocr-enabled", false,
                "app.features.care-agent-enabled", false,
                "app.ocr.enabled", false)));
    }
}
