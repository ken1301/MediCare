package com.medicare.backend.features.booking;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.doctorverification.DoctorCredentialTestFixtures;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:booking-schedule-concurrency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${test.datasource.driver:org.h2.Driver}",
        "spring.datasource.username=${test.datasource.username:sa}",
        "spring.datasource.password=${test.datasource.password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=${test.jpa.database-platform:org.hibernate.dialect.H2Dialect}",
        "spring.jpa.properties.hibernate.dialect=${test.hibernate.dialect:org.hibernate.dialect.H2Dialect}",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class BookingScheduleConcurrencyIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HealthProfileRepository healthProfileRepository;

    @Autowired
    private DoctorVerificationRepository doctorVerificationRepository;

    @Autowired
    private DoctorVerificationAuditRepository doctorVerificationAuditRepository;

    @Autowired
    private BookingRequestRepository bookingRequestRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void concurrentScheduleConfirmationAllowsOnlyOneBookingPerDoctorSlot() throws Exception {
        User doctor = user("booking-race-doctor@example.com", "Booking race doctor", Role.DOCTOR);
        User patient = user("booking-race-patient@example.com", "Booking race patient", Role.USER);
        userRepository.saveAllAndFlush(List.of(doctor, patient));
        DoctorCredentialTestFixtures.persistEligibleDoctor(
                doctorVerificationRepository, doctorVerificationAuditRepository,
                doctor, "RACE-CERT-001", "Family medicine", "Race clinic");
        HealthProfile profile = healthProfileRepository.saveAndFlush(HealthProfile.builder()
                .user(patient)
                .fullName("Booking race profile")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .gender(Gender.OTHER)
                .isChild(false)
                .build());

        BookingRequest firstBooking = bookingRequestRepository.saveAndFlush(pendingBooking(doctor, patient, profile));
        BookingRequest secondBooking = bookingRequestRepository.saveAndFlush(pendingBooking(doctor, patient, profile));
        Instant scheduledAt = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> confirmInTransaction(
                    doctor, firstBooking.getId(), scheduledAt, ready, start));
            Future<String> second = executor.submit(() -> confirmInTransaction(
                    doctor, secondBooking.getId(), scheduledAt, ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> outcomes = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter("APPROVED"::equals).count());
            assertEquals(1, outcomes.stream().filter("CONFLICT"::equals).count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            SecurityContextHolder.clearContext();
        }

        List<BookingRequest> bookings = bookingRequestRepository.findAllByDoctorIdOrderByCreatedAtDescIdDesc(doctor.getId());
        assertEquals(1, bookings.stream().filter(booking -> booking.getStatus() == BookingStatus.APPROVED).count());
        assertEquals(1, bookings.stream().filter(booking -> booking.getStatus() == BookingStatus.PENDING).count());
        List<Appointment> appointments = appointmentRepository.findAll();
        assertEquals(1, appointments.size());
        assertEquals(scheduledAt, appointments.get(0).getAppointmentDate());
    }

    private String confirmInTransaction(
            User doctor,
            Long bookingId,
            Instant scheduledAt,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(doctor.getEmail(), "integration-test", List.of()));
        ready.countDown();
        try {
            assertTrue(start.await(10, TimeUnit.SECONDS));
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    bookingService.confirmSchedule(bookingId, scheduleRequest(scheduledAt)));
            return "APPROVED";
        } catch (BadRequestException exception) {
            assertEquals("Bác sĩ đã có lịch hẹn khác vào thời gian này.", exception.getMessage());
            return "CONFLICT";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static ConfirmBookingScheduleRequest scheduleRequest(Instant scheduledAt) {
        ConfirmBookingScheduleRequest request = new ConfirmBookingScheduleRequest();
        request.setScheduledAt(scheduledAt);
        request.setConfirmedLocation("Race clinic room");
        return request;
    }

    private static BookingRequest pendingBooking(User doctor, User patient, HealthProfile profile) {
        return BookingRequest.builder()
                .doctor(doctor)
                .patient(patient)
                .healthProfile(profile)
                .requestType(BookingRequestType.OFFLINE_CLINIC)
                .status(BookingStatus.PENDING)
                .note("Concurrent scheduling test")
                .build();
    }

    private static User user(String email, String fullName, Role role) {
        return User.builder()
                .email(email)
                .passwordHash("test-hash")
                .fullName(fullName)
                .gender(Gender.OTHER)
                .role(role)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build();
    }
}
