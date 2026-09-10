package com.medicare.backend.features.booking;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;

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

    @Test
    void bookingPageQueriesDeclareFetchPlansAndCountQueries() throws NoSuchMethodException {
        for (String methodName : Arrays.asList(
                "findPageByDoctorIdOrderByCreatedAtDescIdDesc",
                "findPageByPatientIdOrderByCreatedAtDescIdDesc",
                "findPageOrderByCreatedAtDescIdDesc")) {
            Method method = Arrays.stream(BookingRequestRepository.class.getMethods())
                    .filter(candidate -> candidate.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            EntityGraph graph = method.getAnnotation(EntityGraph.class);
            Query query = method.getAnnotation(Query.class);

            assertNotNull(graph);
            assertTrue(Arrays.asList(graph.attributePaths()).containsAll(
                    Arrays.asList("patient", "doctor", "healthProfile", "appointment")));
            assertNotNull(query);
            assertTrue(!query.countQuery().isBlank());
            assertTrue(query.value().contains("ORDER BY b.createdAt DESC, b.id DESC"));
        }
    }
}
