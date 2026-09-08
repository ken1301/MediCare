package com.medicare.backend.features.appointment;

import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppointmentRepositoryFetchPlanContractTest {

    @Test
    void profileAppointmentsFetchHealthProfileForResponseMapping() throws NoSuchMethodException {
        Method method = AppointmentRepository.class.getMethod(
                "findByHealthProfileIdOrderByAppointmentDateDescIdDesc", Long.class);
        assertFetchesHealthProfile(method);
    }

    @Test
    void upcomingAppointmentsFetchHealthProfileForResponseMapping() throws NoSuchMethodException {
        Method method = AppointmentRepository.class.getMethod(
                "findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAscIdAsc",
                Long.class, AppointmentStatus.class, Instant.class);
        assertFetchesHealthProfile(method);
    }

    private void assertFetchesHealthProfile(Method method) {
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("healthProfile"));
    }
}
