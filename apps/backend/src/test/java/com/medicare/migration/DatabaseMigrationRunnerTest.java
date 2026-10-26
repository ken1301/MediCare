package com.medicare.migration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseMigrationRunnerTest {

    @Test
    void migrationModeRequiresItsExplicitModeFlag() {
        assertTrue(DatabaseMigrationRunner.isRequested(new String[] {
                "--spring.profiles.active=prod",
                DatabaseMigrationRunner.RUN_FLAG,
                DatabaseMigrationRunner.CONFIRM_FLAG
        }));
        assertFalse(DatabaseMigrationRunner.isRequested(new String[] {"--spring.profiles.active=prod"}));
    }

    @Test
    void migrationModeFailsBeforeOpeningTheDatabaseWithoutExplicitConfirmation() {
        assertThrows(IllegalStateException.class, () -> DatabaseMigrationRunner.run(new String[] {
                DatabaseMigrationRunner.RUN_FLAG,
                "--spring.profiles.active=prod"
        }));
    }

    @Test
    void migrationRequiresDedicatedPostgresCredentialsInsteadOfRuntimeAppCredentials() {
        Map<String, Object> properties = DatabaseMigrationRunner.migrationDataSourceProperties(
                "jdbc:postgresql://database.example.test:5432/medicare",
                "medicare_migrator",
                "synthetic-test-secret",
                "medicare_app");

        assertEquals("medicare_migrator", properties.get("spring.datasource.username"));
        assertEquals("synthetic-test-secret", properties.get("spring.datasource.password"));
        assertThrows(IllegalStateException.class, () ->
                DatabaseMigrationRunner.migrationDataSourceProperties(
                        "jdbc:postgresql://database.example.test:5432/medicare",
                        "medicare_app",
                        "synthetic-test-secret",
                        "medicare_app"));
        assertThrows(IllegalStateException.class, () ->
                DatabaseMigrationRunner.migrationDataSourceProperties(
                        "jdbc:h2:mem:medicare",
                        "medicare_migrator",
                        "synthetic-test-secret",
                        "medicare_app"));
        assertThrows(IllegalStateException.class, () ->
                DatabaseMigrationRunner.migrationDataSourceProperties(
                        "jdbc:postgresql://database.example.test:5432/medicare",
                        "medicare_migrator",
                        "synthetic-test-secret",
                        null));
        assertThrows(IllegalStateException.class, () ->
                DatabaseMigrationRunner.migrationDataSourceProperties(
                        "jdbc:postgresql://database.example.test:5432/medicare",
                        "medicare_migrator",
                        "synthetic-test-secret",
                        " "));
    }

    @Test
    void migrationModeOverridesApiOnlyReadinessHealthContributors() {
        Map<String, Object> properties = DatabaseMigrationRunner.migrationSafetyOverrides(
                "jdbc:postgresql://database.example.test:5432/medicare",
                "medicare_migrator",
                "synthetic-test-secret",
                "medicare_app");

        assertEquals(Boolean.TRUE, properties.get("spring.flyway.enabled"));
        assertEquals(Boolean.FALSE, properties.get("spring.flyway.baseline-on-migrate"));
        assertEquals(Boolean.TRUE, properties.get("spring.flyway.clean-disabled"));
        assertEquals(Boolean.TRUE, properties.get("spring.flyway.validate-on-migrate"));
        assertEquals(Boolean.FALSE, properties.get("management.endpoint.health.validate-group-membership"));
    }
}
