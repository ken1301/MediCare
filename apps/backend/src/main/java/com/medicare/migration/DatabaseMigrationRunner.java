package com.medicare.migration;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

/**
 * One-shot, migration-only entry point. It runs from the normal executable backend jar,
 * but deliberately starts no HTTP server, JPA/Hibernate, Redis, or application components.
 */
public final class DatabaseMigrationRunner {

    public static final String RUN_FLAG = "--run-database-migrations";
    public static final String CONFIRM_FLAG = "--confirm-migration-run";

    private DatabaseMigrationRunner() {}

    public static boolean isRequested(String[] args) {
        return Arrays.asList(args).contains(RUN_FLAG);
    }

    public static void run(String[] args) {
        if (!Arrays.asList(args).contains(CONFIRM_FLAG)) {
            throw new IllegalStateException(
                    "Database migrations require the explicit " + CONFIRM_FLAG + " argument.");
        }

        Map<String, Object> safetyOverrides = migrationSafetyOverrides(
                System.getenv("MIGRATION_DATASOURCE_URL"),
                System.getenv("MIGRATION_DATASOURCE_USERNAME"),
                System.getenv("MIGRATION_DATASOURCE_PASSWORD"),
                System.getenv("SPRING_DATASOURCE_USERNAME"));

        String[] springArgs = Arrays.stream(args)
                .filter(argument -> !RUN_FLAG.equals(argument) && !CONFIRM_FLAG.equals(argument))
                .toArray(String[]::new);

        SpringApplication application = new SpringApplicationBuilder(MigrationConfiguration.class)
                .web(WebApplicationType.NONE)
                .build();
        application.addInitializers(context -> context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("medicare-migration-safety", safetyOverrides)));

        try (ConfigurableApplicationContext context = application.run(springArgs)) {
            // Flyway's auto-configured initializer applies pending migrations before the
            // context refresh completes. Validate again before reporting a successful run.
            context.getBean(Flyway.class).validate();
        }
    }

    static Map<String, Object> migrationDataSourceProperties(
            String url, String username, String password, String runtimeUsername) {
        if (url == null || !url.startsWith("jdbc:postgresql://")
                || username == null || username.isBlank()
                || password == null || password.isBlank()
                || runtimeUsername == null || runtimeUsername.isBlank()
                || username.equals(runtimeUsername)) {
            throw new IllegalStateException(
                    "Migration requires PostgreSQL and separate non-empty "
                            + "MIGRATION_DATASOURCE_URL/USERNAME/PASSWORD settings plus a known, "
                            + "distinct SPRING_DATASOURCE_USERNAME runtime identity.");
        }

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("spring.datasource.url", url);
        properties.put("spring.datasource.username", username);
        properties.put("spring.datasource.password", password);
        return properties;
    }

    static Map<String, Object> migrationSafetyOverrides(
            String url, String username, String password, String runtimeUsername) {
        Map<String, Object> properties = migrationDataSourceProperties(url, username, password, runtimeUsername);
        properties.put("spring.flyway.enabled", true);
        properties.put("spring.flyway.baseline-on-migrate", false);
        properties.put("spring.flyway.clean-disabled", true);
        properties.put("spring.flyway.validate-on-migrate", true);
        properties.put("spring.flyway.locations", "classpath:db/migration");
        properties.put("spring.jpa.hibernate.ddl-auto", "none");
        // The production readiness group includes Redis, which is deliberately
        // excluded from this migration-only context. Health groups are unused
        // here, so do not fail startup because their API-only contributors are absent.
        properties.put("management.endpoint.health.validate-group-membership", false);
        return properties;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            HibernateJpaAutoConfiguration.class,
            JpaRepositoriesAutoConfiguration.class,
            RedisAutoConfiguration.class,
            RedisRepositoriesAutoConfiguration.class
    })
    static class MigrationConfiguration {}
}
