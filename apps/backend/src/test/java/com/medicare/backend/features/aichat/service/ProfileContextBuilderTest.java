package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextLimitException;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import com.medicare.backend.features.vaccination.entity.VaccinationRecord;
import com.medicare.backend.features.vaccination.enums.DoseStatus;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import com.medicare.backend.features.vaccination.repository.VaccinationRecordRepository;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileContextBuilderTest {

    @Mock
    private MedicationRepository medicationRepository;
    @Mock
    private VaccinationRecordRepository vaccinationRecordRepository;
    @Mock
    private VaccinationDoseRepository vaccinationDoseRepository;
    @Mock
    private GrowthRecordRepository growthRecordRepository;
    @InjectMocks
    private ProfileContextBuilder builder;

    @Test
    void generalAuthorizationReturnsNoContextAndDoesNotReadAnyPrivateRepository() {
        AiChatAuthorization authorization = new AiChatAuthorization(ChatMode.GENERAL, null, null,
                consent(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, Set.of()), null);

        assertNull(builder.build(authorization));

        verifyNoInteractions(medicationRepository, vaccinationRecordRepository, vaccinationDoseRepository,
                growthRecordRepository);
    }

    @Test
    void growthCategorySendsLatestMeasurementsButNotNotes() {
        HealthProfile profile = new HealthProfile();
        profile.setId(15L);
        profile.setFullName("Synthetic Child");
        GrowthRecord record = GrowthRecord.builder()
                .healthProfile(profile)
                .recordDate(LocalDate.of(2026, 11, 30))
                .weightKg(new BigDecimal("16.2"))
                .heightCm(new BigDecimal("104.0"))
                .notes("private growth note")
                .build();
        when(growthRecordRepository.findByHealthProfileIdOrderByRecordDateDescIdDesc(eq(15L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record)));

        var context = builder.build(profileAuthorization(profile, Set.of(AiChatDataCategory.GROWTH_RECORD)));

        assertEquals(1, context.facts().size());
        assertEquals(AiChatDataCategory.GROWTH_RECORD, context.facts().get(0).category());
        assertTrue(context.facts().get(0).value().contains("weightKg=16.2"));
        assertTrue(context.facts().get(0).value().contains("heightCm=104.0"));
        assertTrue(context.facts().get(0).value().contains("recordDate=2026-11-30"));
        assertTrue(!context.facts().get(0).value().contains("private growth note"));
        assertTrue(!context.facts().get(0).value().contains("Synthetic Child"));
        verifyNoInteractions(medicationRepository, vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void basicHealthIncludesOnlyAgeBandAllergiesAndChronicConditions() {
        HealthProfile profile = new HealthProfile();
        profile.setId(12L);
        profile.setFullName("Synthetic Name");
        profile.setDateOfBirth(LocalDate.of(1980, 2, 3));
        profile.setAllergies("Penicillin");
        profile.setChronicDiseases("Asthma");
        profile.setNotes("do not send this free text");
        AiChatAuthorization authorization = profileAuthorization(profile, Set.of(AiChatDataCategory.BASIC_HEALTH));

        var context = builder.build(authorization);

        assertEquals("subject", context.profileRef());
        assertEquals(3, context.facts().size());
        assertTrue(context.facts().stream().anyMatch(f -> f.ref().equals("profile:basic:age-band")
                && !f.value().contains("1980") && !f.value().contains("02-03")));
        assertTrue(context.facts().stream().anyMatch(f -> f.value().equals("Penicillin")));
        assertTrue(context.facts().stream().anyMatch(f -> f.value().equals("Asthma")));
        assertTrue(context.facts().stream().noneMatch(f -> f.value().contains("Synthetic Name")
                || f.value().contains("do not send") || f.value().contains("1980-02-03")));
        verifyNoInteractions(medicationRepository, vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void medicationCategoryQueriesOnlyTheAuthorizedProfileAndExcludesNotes() {
        HealthProfile profile = new HealthProfile();
        profile.setId(13L);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Example medicine")
                .dosage("one tablet")
                .frequency(MedicationFrequency.DAILY)
                .timesPerDay(1)
                .startDate(LocalDate.of(2026, 1, 1))
                .status(MedicationStatus.ACTIVE)
                .notes("private medication note")
                .build();
        medication.setId(130L);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(medicationRepository.findCurrentByHealthProfileId(13L, today)).thenReturn(List.of(medication));

        var context = builder.build(profileAuthorization(profile, Set.of(AiChatDataCategory.MEDICATION_SCHEDULE)));

        assertEquals(1, context.facts().size());
        assertEquals(AiChatDataCategory.MEDICATION_SCHEDULE, context.facts().get(0).category());
        assertTrue(context.facts().get(0).value().contains("Example medicine"));
        assertTrue(!context.facts().get(0).value().contains("private medication note"));
        // Courses that ended are not in use and must not reach the chat.
        verifyNoMoreInteractions(medicationRepository);
        verifyNoInteractions(vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void medicationOverflowFailsClosedInsteadOfSilentlyTruncatingContext() {
        HealthProfile profile = new HealthProfile();
        profile.setId(14L);
        Medication medication = Medication.builder()
                .healthProfile(profile)
                .medicineName("Example")
                .frequency(MedicationFrequency.DAILY)
                .startDate(LocalDate.of(2026, 1, 1))
                .status(MedicationStatus.ACTIVE)
                .build();
        List<Medication> overLimit = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            overLimit.add(medication);
        }
        when(medicationRepository.findCurrentByHealthProfileId(eq(14L), any())).thenReturn(overLimit);

        assertThrows(AiChatContextLimitException.class,
                () -> builder.build(profileAuthorization(profile, Set.of(AiChatDataCategory.MEDICATION_SCHEDULE))));

        verifyNoInteractions(vaccinationRecordRepository, vaccinationDoseRepository);
    }

    @Test
    void vaccinationContextIncludesScheduleFieldsButExcludesLocationAndFreeTextNotes() {
        HealthProfile profile = new HealthProfile();
        profile.setId(15L);
        VaccinationRecord record = VaccinationRecord.builder()
                .healthProfile(profile)
                .vaccineName("Example vaccine")
                .totalDoses(2)
                .doseIntervalDays(30)
                .notes("private plan note")
                .build();
        record.setId(150L);
        VaccinationDose dose = VaccinationDose.builder()
                .vaccinationRecord(record)
                .doseNumber(1)
                .scheduledDate(LocalDate.of(2026, 12, 1))
                .status(DoseStatus.PENDING)
                .location("private clinic")
                .administeredBy("private person")
                .notes("private dose note")
                .build();
        dose.setId(1501L);
        when(vaccinationRecordRepository.findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(
                eq(15L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record), PageRequest.of(0, 51), 1));
        when(vaccinationDoseRepository.findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(List.of(150L)))
                .thenReturn(List.of(dose));

        var context = builder.build(profileAuthorization(profile, Set.of(AiChatDataCategory.VACCINATION_SCHEDULE)));

        assertEquals(2, context.facts().size());
        assertTrue(context.facts().stream().anyMatch(f -> f.value().contains("Example vaccine")));
        assertTrue(context.facts().stream().noneMatch(f -> f.value().contains("private clinic")
                || f.value().contains("private person") || f.value().contains("private plan note")
                || f.value().contains("private dose note")));
        verify(vaccinationRecordRepository).findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(
                eq(15L), any(Pageable.class));
    }

    @Test
    void expiredConsentCannotBuildProfileContext() {
        HealthProfile profile = new HealthProfile();
        profile.setId(16L);
        AiChatConsent profileConsent = consent(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT,
                profile, Set.of(AiChatDataCategory.BASIC_HEALTH));
        profileConsent.setExpiresAt(Instant.now().minusSeconds(1));
        AiChatAuthorization authorization = new AiChatAuthorization(ChatMode.PROFILE, null, profile,
                consent(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, Set.of()), profileConsent);

        assertThrows(AccessDeniedException.class, () -> builder.build(authorization));

        verifyNoInteractions(medicationRepository, vaccinationRecordRepository, vaccinationDoseRepository);
    }

    private AiChatAuthorization profileAuthorization(HealthProfile profile, Set<AiChatDataCategory> categories) {
        return new AiChatAuthorization(ChatMode.PROFILE, null, profile,
                consent(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, Set.of()),
                consent(AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT, profile, categories));
    }

    private AiChatConsent consent(
            AiChatConsentPurpose purpose,
            HealthProfile profile,
            Set<AiChatDataCategory> categories) {
        AiChatConsent consent = AiChatConsent.builder()
                .purpose(purpose)
                .subjectProfile(profile)
                .dataCategories(categories)
                .noticeVersion("ai-chat-notice.v1")
                .grantedAt(Instant.now().minusSeconds(10))
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        consent.setId(1L);
        return consent;
    }
}
