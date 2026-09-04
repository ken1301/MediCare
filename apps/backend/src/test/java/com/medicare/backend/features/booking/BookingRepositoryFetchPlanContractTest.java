package com.medicare.backend.features.booking;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingRepositoryFetchPlanContractTest {

    @Test
    void consultationInboxThreadQueryFetchesParticipantUsers() throws NoSuchMethodException {
        Method method = ConsultationThreadRepository.class.getMethod(
                "findAllByPatientIdOrDoctorId", Long.class, Long.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).containsAll(
                Arrays.asList("patient", "doctor")));
    }

    @Test
    void consultationInboxBookingQueryFetchesFieldsUsedByResponseMapping() throws NoSuchMethodException {
        Method method = BookingRequestRepository.class.getMethod(
                "findAllByThreadIdInAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc",
                Collection.class, BookingRequestType.class, Collection.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).containsAll(
                Arrays.asList("patient", "healthProfile", "thread")));
    }
}