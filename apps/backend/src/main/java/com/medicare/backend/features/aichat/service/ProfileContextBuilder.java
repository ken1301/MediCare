package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextLimitException;
import com.medicare.backend.features.growth.entity.GrowthRecord;
import com.medicare.backend.features.growth.repository.GrowthRecordRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import com.medicare.backend.features.vaccination.entity.VaccinationRecord;
import com.medicare.backend.features.vaccination.repository.VaccinationDoseRepository;
import com.medicare.backend.features.vaccination.repository.VaccinationRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;

@Service
public class ProfileContextBuilder {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_MEDICATIONS = 50;
    private static final int MAX_VACCINATION_RECORDS = 50;
    private static final int MAX_VACCINATION_DOSES = 100;
    private static final int MAX_FIELD_LENGTH = 500;
    private static final int MAX_FACTS = 100;
    private static final int MAX_GROWTH_RECORDS = 5;

    private final MedicationRepository medicationRepository;
    private final VaccinationRecordRepository vaccinationRecordRepository;
    private final VaccinationDoseRepository vaccinationDoseRepository;
    private final GrowthRecordRepository growthRecordRepository;

    public ProfileContextBuilder(
            MedicationRepository medicationRepository,
            VaccinationRecordRepository vaccinationRecordRepository,
            VaccinationDoseRepository vaccinationDoseRepository,
            GrowthRecordRepository growthRecordRepository) {
        this.medicationRepository = medicationRepository;
        this.vaccinationRecordRepository = vaccinationRecordRepository;
        this.vaccinationDoseRepository = vaccinationDoseRepository;
        this.growthRecordRepository = growthRecordRepository;
    }

    /**
     * Builds the narrow context allowed by the active profile grant. A null result
     * is the only valid GENERAL-mode result and performs no private repository reads.
     */
    public AiChatProfileContext build(AiChatAuthorization authorization) {
        if (authorization == null) {
            throw new AccessDeniedException("AI chat authorization is required");
        }
        if (authorization.mode() == ChatMode.GENERAL) {
            if (authorization.profile() != null || authorization.profileConsent() != null) {
                throw new AccessDeniedException("GENERAL mode cannot contain profile context");
            }
            return null;
        }
        if (authorization.mode() != ChatMode.PROFILE) {
            throw new AccessDeniedException("Supported chat mode is required");
        }

        HealthProfile profile = authorization.profile();
        AiChatConsent profileConsent = authorization.profileConsent();
        if (profile == null || profile.getId() == null || profileConsent == null
                || profileConsent.getPurpose() != AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT
                || profileConsent.getSubjectProfile() == null
                || !profile.getId().equals(profileConsent.getSubjectProfile().getId())
                || !Objects.equals(authorization.familyId(),
                        profileConsent.getFamily() == null ? null : profileConsent.getFamily().getId())
                || profileConsent.getRevokedAt() != null
                || profileConsent.getExpiresAt() == null
                || !profileConsent.getExpiresAt().isAfter(Instant.now())) {
            throw new AccessDeniedException("Active profile AI consent is required");
        }
        AiChatConsent messageConsent = authorization.messageConsent();
        if (messageConsent == null
                || messageConsent.getPurpose() != AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING
                || !Objects.equals(authorization.familyId(),
                        messageConsent.getFamily() == null ? null : messageConsent.getFamily().getId())
                || messageConsent.getRevokedAt() != null
                || messageConsent.getExpiresAt() == null
                || !messageConsent.getExpiresAt().isAfter(Instant.now())) {
            throw new AccessDeniedException("Active message processing consent is required");
        }

        Set<AiChatDataCategory> categories = profileConsent.getDataCategories();
        if (categories == null || categories.isEmpty()) {
            throw new AccessDeniedException("No profile data categories are authorized");
        }
        Instant asOf = Instant.now();
        List<AiChatContextFact> facts = new ArrayList<>();
        if (categories.contains(AiChatDataCategory.BASIC_HEALTH)) {
            addBasicHealthFacts(profile, facts);
        }
        if (categories.contains(AiChatDataCategory.MEDICATION_SCHEDULE)) {
            addMedicationFacts(profile.getId(), facts);
        }
        if (categories.contains(AiChatDataCategory.VACCINATION_SCHEDULE)) {
            addVaccinationFacts(profile.getId(), facts);
        }
        if (categories.contains(AiChatDataCategory.GROWTH_RECORD)) {
            addGrowthFacts(profile.getId(), facts);
        }
        if (facts.size() > MAX_FACTS) {
            throw new AiChatContextLimitException();
        }
        return new AiChatProfileContext("subject", asOf, List.copyOf(facts));
    }

    private void addBasicHealthFacts(HealthProfile profile, List<AiChatContextFact> facts) {
        LocalDate birthDate = profile.getDateOfBirth();
        if (birthDate != null) {
            int age = Period.between(birthDate, LocalDate.now(ZoneOffset.UTC)).getYears();
            if (age >= 0) {
                String ageBand = age < 18 ? "under_18" : age < 65 ? "18_to_64" : "65_plus";
                facts.add(fact("profile:basic:age-band", AiChatDataCategory.BASIC_HEALTH,
                        "Age group", ageBand, profile.getUpdatedAt()));
            }
        }
        addTextFact("profile:basic:allergies", "Reported allergies", profile.getAllergies(),
                AiChatDataCategory.BASIC_HEALTH, profile.getUpdatedAt(), facts);
        addTextFact("profile:basic:chronic-conditions", "Reported chronic conditions", profile.getChronicDiseases(),
                AiChatDataCategory.BASIC_HEALTH, profile.getUpdatedAt(), facts);
        // Full name, exact date of birth, notes, contact details, and avatar are excluded.
    }

    private void addMedicationFacts(Long profileId, List<AiChatContextFact> facts) {
        List<Medication> current = medicationRepository.findCurrentByHealthProfileId(
                profileId, LocalDate.now(BUSINESS_ZONE));
        if (current.size() > MAX_MEDICATIONS) {
            throw new AiChatContextLimitException();
        }
        int sequence = 0;
        for (Medication medication : current) {
            String value = "name=" + requireBounded(medication.getMedicineName())
                    + "; dosage=" + optionalBounded(medication.getDosage())
                    + "; quantity=" + (medication.getDoseQuantity() == null ? "" : medication.getDoseQuantity())
                    + "; unit=" + (medication.getDoseUnit() == null ? "" : medication.getDoseUnit().name())
                    + "; frequency=" + (medication.getFrequency() == null ? "" : medication.getFrequency().name())
                    + "; timesPerDay=" + (medication.getTimesPerDay() == null ? "" : medication.getTimesPerDay())
                    + "; timeSlots=" + optionalBounded(medication.getTimeSlots())
                    + "; startDate=" + medication.getStartDate()
                    + "; endDate=" + medication.getEndDate()
                    + "; status=" + (medication.getStatus() == null ? "" : medication.getStatus().name());
            facts.add(fact("profile:medication:" + ++sequence, AiChatDataCategory.MEDICATION_SCHEDULE,
                    "Saved medication schedule", requireBounded(value), medication.getUpdatedAt()));
        }
    }

    private void addVaccinationFacts(Long profileId, List<AiChatContextFact> facts) {
        Page<VaccinationRecord> page = vaccinationRecordRepository.findPageByHealthProfileIdOrderByCreatedAtAscIdAsc(
                profileId, PageRequest.of(0, MAX_VACCINATION_RECORDS + 1,
                        Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"))));
        if (page.hasNext() || page.getNumberOfElements() > MAX_VACCINATION_RECORDS) {
            throw new AiChatContextLimitException();
        }
        List<VaccinationRecord> records = page.getContent();
        Map<Long, Integer> recordSequence = new HashMap<>();
        List<Long> recordIds = records.stream().map(VaccinationRecord::getId).toList();
        int sequence = 0;
        for (VaccinationRecord record : records) {
            recordSequence.put(record.getId(), ++sequence);
            String value = "vaccine=" + requireBounded(record.getVaccineName())
                    + "; totalDoses=" + record.getTotalDoses()
                    + "; intervalDays=" + record.getDoseIntervalDays();
            facts.add(fact("profile:vaccination:record:" + sequence,
                    AiChatDataCategory.VACCINATION_SCHEDULE,
                    "Saved vaccination plan", requireBounded(value), record.getUpdatedAt()));
        }
        if (recordIds.isEmpty()) {
            return;
        }
        List<VaccinationDose> doses = vaccinationDoseRepository
                .findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(recordIds);
        if (doses.size() > MAX_VACCINATION_DOSES) {
            throw new AiChatContextLimitException();
        }
        Map<Long, Integer> doseSequence = new HashMap<>();
        for (VaccinationDose dose : doses) {
            Long recordId = dose.getVaccinationRecord().getId();
            Integer recordIndex = recordSequence.get(recordId);
            if (recordIndex == null) {
                throw new AccessDeniedException("Vaccination data escaped the selected profile scope");
            }
            int index = doseSequence.merge(recordId, 1, Integer::sum);
            String value = "doseNumber=" + dose.getDoseNumber()
                    + "; status=" + (dose.getStatus() == null ? "" : dose.getStatus().name())
                    + "; administeredDate=" + dose.getDateAdministered()
                    + "; scheduledDate=" + dose.getScheduledDate();
            facts.add(fact("profile:vaccination:" + recordIndex + ":dose:" + index,
                    AiChatDataCategory.VACCINATION_SCHEDULE,
                    "Saved vaccination dose", requireBounded(value), dose.getUpdatedAt()));
        }
    }

    /** Latest measurements only; notes are free text and stay out of the prompt. */
    private void addGrowthFacts(Long profileId, List<AiChatContextFact> facts) {
        List<GrowthRecord> records = growthRecordRepository
                .findByHealthProfileIdOrderByRecordDateDescIdDesc(profileId, PageRequest.of(0, MAX_GROWTH_RECORDS))
                .getContent();
        int sequence = 0;
        for (GrowthRecord record : records) {
            if (record.getHealthProfile() == null || !profileId.equals(record.getHealthProfile().getId())) {
                throw new AccessDeniedException("Growth data escaped the selected profile scope");
            }
            String value = "recordDate=" + record.getRecordDate()
                    + "; weightKg=" + (record.getWeightKg() == null ? "" : record.getWeightKg().toPlainString())
                    + "; heightCm=" + (record.getHeightCm() == null ? "" : record.getHeightCm().toPlainString())
                    + "; headCircumferenceCm=" + (record.getHeadCircumferenceCm() == null
                            ? "" : record.getHeadCircumferenceCm().toPlainString())
                    + "; bmi=" + (record.getBmi() == null ? "" : record.getBmi().toPlainString());
            facts.add(fact("profile:growth:" + ++sequence, AiChatDataCategory.GROWTH_RECORD,
                    "Saved growth measurement", requireBounded(value), record.getUpdatedAt()));
        }
    }

    private void addTextFact(
            String ref,
            String label,
            String raw,
            AiChatDataCategory category,
            Instant updatedAt,
            List<AiChatContextFact> facts) {
        if (raw != null && !raw.isBlank()) {
            facts.add(fact(ref, category, label, requireBounded(raw.trim()), updatedAt));
        }
    }

    private AiChatContextFact fact(
            String ref,
            AiChatDataCategory category,
            String label,
            String value,
            Instant updatedAt) {
        return new AiChatContextFact(ref, category, label, value, updatedAt);
    }

    private String optionalBounded(String value) {
        return value == null ? "" : requireBounded(value);
    }

    private String requireBounded(String value) {
        if (value == null || value.length() > MAX_FIELD_LENGTH) {
            throw new AiChatContextLimitException();
        }
        return value;
    }
}
