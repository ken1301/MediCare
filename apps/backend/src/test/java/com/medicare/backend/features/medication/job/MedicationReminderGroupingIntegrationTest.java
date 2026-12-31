package com.medicare.backend.features.medication.job;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@SpringBootTest(properties = {
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:medication-reminder-grouping;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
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
class MedicationReminderGroupingIntegrationTest {

    /** 20:00 in Vietnam. Far from now, so the scheduled job never picks it up. */
    private static final Instant EVENING = Instant.parse("2030-01-01T13:00:00Z");

    @Autowired
    private UserRepository users;
    @Autowired
    private HealthProfileRepository profiles;
    @Autowired
    private MedicationRepository medications;
    @Autowired
    private MedicationLogRepository logs;
    @Autowired
    private MedicationReminderProcessor processor;
    @MockitoBean
    private NotificationService notifications;

    private HealthProfile profile;

    @BeforeEach
    void createProfile() {
        profile = newProfile();
    }

    @Test
    void medicinesDueTogetherShareOneReminder() {
        MedicationLog first = dose(profile, EVENING, MedicationLogStatus.PENDING);
        MedicationLog second = dose(profile, EVENING, MedicationLogStatus.PENDING);
        MedicationLog third = dose(profile, EVENING, MedicationLogStatus.PENDING);

        // The job passes every due dose; the later ones are already covered.
        processor.process(first.getId());
        processor.process(second.getId());
        processor.process(third.getId());

        verifyReminder("Đến giờ uống thuốc · 3 thuốc lúc 20:00", first);
        verifyNoMoreInteractions(notifications);
        assertTrue(isNotified(first));
        assertTrue(isNotified(second));
        assertTrue(isNotified(third));
    }

    @Test
    void otherTimesAndOtherProfilesKeepTheirOwnReminder() {
        MedicationLog evening = dose(profile, EVENING, MedicationLogStatus.PENDING);
        MedicationLog later = dose(profile, EVENING.plusSeconds(300), MedicationLogStatus.PENDING);
        MedicationLog otherPerson = dose(newProfile(), EVENING, MedicationLogStatus.PENDING);

        processor.process(evening.getId());

        verifyReminder("Đến giờ uống thuốc · 1 thuốc lúc 20:00", evening);
        verifyNoMoreInteractions(notifications);
        assertFalse(isNotified(later));
        assertFalse(isNotified(otherPerson));
    }

    @Test
    void takenAndSkippedDosesAreNotCounted() {
        dose(profile, EVENING, MedicationLogStatus.TAKEN);
        dose(profile, EVENING, MedicationLogStatus.SKIPPED);
        MedicationLog pending = dose(profile, EVENING, MedicationLogStatus.PENDING);

        processor.process(pending.getId());

        verifyReminder("Đến giờ uống thuốc · 1 thuốc lúc 20:00", pending);
    }

    @Test
    void medicineAddedAfterTheReminderIsRemindedOnItsOwn() {
        MedicationLog first = dose(profile, EVENING, MedicationLogStatus.PENDING);
        processor.process(first.getId());
        MedicationLog added = dose(profile, EVENING, MedicationLogStatus.PENDING);

        processor.process(added.getId());

        verifyReminder("Đến giờ uống thuốc · 1 thuốc lúc 20:00", first);
        verifyReminder("Đến giờ uống thuốc · 1 thuốc lúc 20:00", added);
    }

    @Test
    void deletedProfileIsNotReminded() {
        MedicationLog pending = dose(profile, EVENING, MedicationLogStatus.PENDING);
        profile.setDeletedAt(Instant.now());
        profiles.saveAndFlush(profile);

        processor.process(pending.getId());

        verifyNoInteractions(notifications);
        assertFalse(isNotified(pending));
    }

    @Test
    void failedDeliveryLeavesTheWholeGroupToRetry() {
        MedicationLog first = dose(profile, EVENING, MedicationLogStatus.PENDING);
        MedicationLog second = dose(profile, EVENING, MedicationLogStatus.PENDING);
        doThrow(new IllegalStateException("notification failure"))
                .when(notifications).createMedicationReminderIfAbsent(
                        anyList(), anyString(), anyString(), anyLong());

        assertThrows(IllegalStateException.class, () -> processor.process(first.getId()));

        assertFalse(isNotified(first));
        assertFalse(isNotified(second));
    }

    private void verifyReminder(String title, MedicationLog reference) {
        verify(notifications).createMedicationReminderIfAbsent(
                anyList(), eq(title), eq("Mở lịch uống thuốc để xem chi tiết."), eq(reference.getId()));
    }

    private boolean isNotified(MedicationLog log) {
        return logs.findById(log.getId()).orElseThrow().getIsNotified();
    }

    private MedicationLog dose(HealthProfile owner, Instant at, MedicationLogStatus status) {
        Medication medication = medications.saveAndFlush(Medication.builder()
                .healthProfile(owner)
                .medicineName("Medicine " + UUID.randomUUID())
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.of(2030, 1, 1))
                .status(MedicationStatus.ACTIVE)
                .build());
        return logs.saveAndFlush(MedicationLog.builder()
                .medication(medication)
                .scheduledTime(at)
                .status(status)
                .build());
    }

    private HealthProfile newProfile() {
        User owner = users.saveAndFlush(User.builder()
                .email("reminder-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-hash")
                .fullName("Reminder owner")
                .gender(Gender.OTHER)
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .isVerified(true)
                .isActive(true)
                .build());
        return profiles.saveAndFlush(HealthProfile.builder()
                .user(owner).fullName("Reminder profile").gender(Gender.OTHER).isChild(false).build());
    }
}
