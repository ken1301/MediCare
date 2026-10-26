package com.medicare.backend.features.booking;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationMessageRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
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

    @Test
    void availableDoctorPageQueryDeclaresRoleAndActiveFilters() throws NoSuchMethodException {
        Method method = DoctorVerificationRepository.class.getMethod(
                "findPageByStatusAndUserRoleAndUserActive",
                com.medicare.backend.features.doctorverification.enums.VerificationStatus.class,
                com.medicare.backend.features.auth.enums.Role.class,
                java.time.LocalDate.class,
                org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("user"));
        assertNotNull(query);
        assertTrue(query.value().contains("u.role = :role"));
        assertTrue(query.value().contains("u.isActive = true"));
        assertTrue(!query.countQuery().isBlank());
    }

    @Test
    void consultationInboxPageQueryCountsOnlyEligibleParticipantThreads() throws NoSuchMethodException {
        Method method = ConsultationThreadRepository.class.getMethod(
                "findPageByParticipantIdAndBookingStatusIn",
                Long.class, BookingRequestType.class, Collection.class,
                org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).containsAll(
                Arrays.asList("patient", "doctor")));
        assertNotNull(query);
        assertTrue(query.value().contains("EXISTS"));
        assertTrue(query.value().contains("booking.status IN :statuses"));
        assertTrue(!query.countQuery().isBlank());
    }

    @Test
    void consultationMessagePageQueryFetchesSenderAndDeclaresCount() throws NoSuchMethodException {
        Method method = ConsultationMessageRepository.class.getMethod(
                "findPageByThreadIdOrderByCreatedAtAscIdAsc",
                Long.class, org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("sender"));
        assertNotNull(query);
        assertTrue(query.value().contains("message.thread.id = :threadId"));
        assertTrue(query.value().contains("ORDER BY message.createdAt ASC, message.id ASC"));
        assertTrue(!query.countQuery().isBlank());
    }

    @Test
    void latestConsultationMessagePageIsOrderedNewestFirstForBoundedHistoryLoading() throws NoSuchMethodException {
        Method method = ConsultationMessageRepository.class.getMethod(
                "findLatestPageByThreadId",
                Long.class, org.springframework.data.domain.Pageable.class);
        EntityGraph graph = method.getAnnotation(EntityGraph.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(graph);
        assertTrue(Arrays.asList(graph.attributePaths()).contains("sender"));
        assertNotNull(query);
        assertTrue(query.value().contains("ORDER BY message.createdAt DESC, message.id DESC"));
        assertTrue(!query.countQuery().isBlank());
    }
}
