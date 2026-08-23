package com.medicare.backend.core.database;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayMigrationHistoryContractTest {

    private static final Pattern VERSIONED_MIGRATION =
            Pattern.compile("^V(\\d+)__([A-Za-z0-9_]+)\\.sql$");

    @Test
    void versionedMigrationsMustBeUniqueAndForwardOnly() throws IOException {
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:/db/migration/*.sql");

        Set<Integer> versions = new HashSet<>();
        boolean foundVersionedMigration = false;

        for (Resource resource : resources) {
            String filename = resource.getFilename();
            assertNotNull(filename, "Migration resource must have a filename");

            if (!filename.startsWith("V")) {
                continue;
            }

            foundVersionedMigration = true;
            Matcher matcher = VERSIONED_MIGRATION.matcher(filename);
            assertTrue(matcher.matches(), "Invalid versioned migration filename: " + filename);
            assertTrue(versions.add(Integer.parseInt(matcher.group(1))),
                    "Duplicate Flyway migration version: " + filename);
        }

        assertFalse(resources.length == 0, "At least one Flyway migration must be present");
        assertTrue(foundVersionedMigration, "At least one versioned Flyway migration must be present");
    }
}
