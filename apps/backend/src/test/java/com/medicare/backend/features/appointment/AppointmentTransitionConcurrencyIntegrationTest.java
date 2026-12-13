package com.medicare.backend.features.appointment;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.appointment.service.AppointmentService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:appointment-transition-concurrency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "spring.cache.type=none",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class AppointmentTransitionConcurrencyIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private BookingRequestRepository bookingRequestRepository;

    @Autowired
    private AppointmentService appointmentService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void personalAppointmentHasOneTerminalState() throws Exception {
        raceTransitions(false);
    }

    @Test
    void linkedAppointmentRejectsBothPersonalTransitions() throws Exception {
        raceTransitions(true);
    }

    private void raceTransitions(boolean linked) throws Exception {
        User owner = userRepository.saveAndFlush(user(
                "appointment-race-owner-" + linked + "@example.com", "Appointment race owner"));
        User doctor = userRepository.saveAndFlush(user(
                "appointment-race-doctor-" + linked + "@example.com", "Appointment race doctor"));
        HealthProfile profile = healthProfileRepository.saveAndFlush(HealthProfile.builder()
                .user(owner)
                .fullName("Appointment race profile")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .gender(Gender.OTHER)
                .isChild(false)
                .build());
        Appointment appointment = appointmentRepository.saveAndFlush(Appointment.builder()
                .healthProfile(profile)
                .doctorName(doctor.getFullName())
                .hospitalName("Race clinic")
                .address("Race clinic room")
                .appointmentDate(Instant.now().minusSeconds(7200))
                .status(AppointmentStatus.SCHEDULED)
                .notes("Concurrent transition test")
                .build());
        BookingRequest booking = linked ? bookingRequestRepository.saveAndFlush(BookingRequest.builder()
                .patient(owner)
                .doctor(doctor)
                .healthProfile(profile)
                .requestType(BookingRequestType.OFFLINE_CLINIC)
                .status(BookingStatus.APPROVED)
                .note("Concurrent transition booking")
                .scheduledAt(appointment.getAppointmentDate())
                .appointment(appointment)
                .build()) : null;

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> complete = executor.submit(() -> transitionInTransaction(
                    owner, appointment.getId(), true, ready, start));
            Future<String> cancel = executor.submit(() -> transitionInTransaction(
                    owner, appointment.getId(), false, ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> outcomes = List.of(
                    complete.get(20, TimeUnit.SECONDS),
                    cancel.get(20, TimeUnit.SECONDS));
            assertEquals(linked ? 0 : 1, outcomes.stream().filter("COMPLETED"::equals).count()
                    + outcomes.stream().filter("CANCELLED"::equals).count());
            assertEquals(linked ? 2 : 1, outcomes.stream().filter("REJECTED"::equals).count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
        }

        Appointment savedAppointment = appointmentRepository.findById(appointment.getId()).orElseThrow();
        if (linked) {
            assertEquals(AppointmentStatus.SCHEDULED, savedAppointment.getStatus());
            assertEquals(BookingStatus.APPROVED,
                    bookingRequestRepository.findById(booking.getId()).orElseThrow().getStatus());
        } else {
            assertTrue(savedAppointment.getStatus() == AppointmentStatus.COMPLETED
                    || savedAppointment.getStatus() == AppointmentStatus.CANCELLED);
        }
    }

    private String transitionInTransaction(
            User owner,
            Long appointmentId,
            boolean complete,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                if (complete) {
                    appointmentService.completeAppointment(appointmentId);
                } else {
                    appointmentService.cancelAppointment(appointmentId);
                }
            });
            return complete ? "COMPLETED" : "CANCELLED";
        } catch (BadRequestException exception) {
            return "REJECTED";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static User user(String email, String fullName) {
        return User.builder()
                .email(email)
                .passwordHash("test-hash")
                .fullName(fullName)
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build();
    }
}
