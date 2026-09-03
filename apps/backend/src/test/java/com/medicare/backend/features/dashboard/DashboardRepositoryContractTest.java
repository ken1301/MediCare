package com.medicare.backend.features.dashboard;

import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardRepositoryContractTest {

    @Test
    void medicationDashboardQueriesUseAnExclusiveUpperTimeBoundary() throws NoSuchMethodException {
        assertExclusiveUpperBoundary("findPendingTasksForFamilyToday", Long.class, MedicationLogStatus.class,
                Instant.class, Instant.class);
        assertExclusiveUpperBoundary("findPendingTasksForProfileToday", Long.class, MedicationLogStatus.class,
                Instant.class, Instant.class);
    }

    private void assertExclusiveUpperBoundary(String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Method method = MedicationLogRepository.class.getMethod(methodName, parameterTypes);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query, methodName + " must keep an explicit dashboard query");
        assertTrue(query.value().contains("m.scheduledTime >= :startOfDay"));
        assertTrue(query.value().contains("m.scheduledTime < :endOfDay"));
        assertFalse(query.value().contains("m.scheduledTime BETWEEN :startOfDay AND :endOfDay"));
    }
}