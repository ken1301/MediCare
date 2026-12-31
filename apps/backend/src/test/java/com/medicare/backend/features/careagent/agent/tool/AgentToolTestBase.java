package com.medicare.backend.features.careagent.agent.tool;

import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.BASIC_HEALTH;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.DOCTOR_AVAILABILITY;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.MEDICATION_LOG;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.MEDICATION_SCHEDULE;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.agent.AgentReplyGuard;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.doctorverification.DoctorCredentialTestFixtures;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import com.medicare.backend.features.medication.repository.MedicationLogRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

abstract class AgentToolTestBase extends CareAgentIntegrationTestBase {

    protected static final LocalDate TODAY = LocalDate.now(AgentDates.ZONE);
    protected static final Set<AiChatDataCategory> ALL =
            EnumSet.of(BASIC_HEALTH, MEDICATION_SCHEDULE, MEDICATION_LOG, DOCTOR_AVAILABILITY);

    @Autowired
    protected AgentToolbox toolbox;
    @Autowired
    protected MedicationLogRepository logs;
    @Autowired
    protected DoctorVerificationRepository verifications;
    @Autowired
    protected DoctorVerificationAuditRepository verificationAudits;
    @Autowired
    protected BookingRequestRepository bookings;
    @Autowired
    protected ActionDraftService drafts;

    @Autowired
    protected AgentReplyGuard guard;

    /** What the user would read if the model said this after the tool ran. */
    protected String said(AgentToolResult result, String reply) {
        return guard.guard(reply, List.of(), result.doses(), false, Set.of()).reply();
    }

    protected final ObjectMapper mapper = new ObjectMapper();

    protected AgentToolResult run(Set<AiChatDataCategory> categories, String tool, Map<String, Object> arguments) {
        return toolbox.run(context(categories, null), tool, arguments);
    }

    protected AgentToolContext context(Set<AiChatDataCategory> categories, Long prescriptionDraftId) {
        return new AgentToolContext(owner.getId(), profile.getId(), null, categories, prescriptionDraftId,
                new DoctorRefs(List.of()), new ArrayList<>());
    }

    protected static Map<String, Object> slots(String specialty) {
        return Map.of("specialty", specialty,
                "fromDate", TODAY.plusDays(1).toString(), "toDate", TODAY.plusDays(3).toString());
    }

    protected JsonNode json(AgentToolResult result) {
        return mapper.valueToTree(result.data());
    }

    protected String code(AgentToolResult result) {
        assertThat(result.ok()).isFalse();
        return json(result).get("code").asText();
    }

    protected void assertInvalid(AgentToolResult result) {
        assertThat(code(result)).isEqualTo("INVALID_ARGUMENTS");
        assertThat(json(result).get("hint").asText()).isNotBlank();
    }

    protected Medication saved(String name, MedicationStatus status) {
        return medications.saveAndFlush(Medication.builder()
                .healthProfile(profile).medicineName(name).frequency(MedicationFrequency.DAILY)
                .doseQuantity(new BigDecimal("2.500")).doseUnit(MedicineUnit.ML)
                .startDate(TODAY.minusDays(20)).status(status).build());
    }

    protected void dose(Medication medicine, LocalDate day, String time, MedicationLogStatus status) {
        logs.saveAndFlush(MedicationLog.builder().medication(medicine).status(status)
                .scheduledTime(day.atTime(LocalTime.parse(time)).atZone(AgentDates.ZONE).toInstant()).build());
    }

    protected User doctor(String name, String specialty, String facility) {
        User doctor = newUser();
        doctor.setRole(Role.DOCTOR);
        doctor.setFullName(name);
        doctor = users.saveAndFlush(doctor);
        DoctorCredentialTestFixtures.persistEligibleDoctor(verifications, verificationAudits, doctor,
                "CERT-" + unique(), specialty, facility);
        return doctor;
    }

    protected Long prescription(String... names) {
        List<CreateMedicationRequest> medicines = new ArrayList<>();
        for (String name : names) {
            CreateMedicationRequest medicine = new CreateMedicationRequest();
            medicine.setMedicineName(name);
            medicine.setFrequency(MedicationFrequency.DAILY);
            medicine.setStartDate(TODAY);
            medicine.setTimeSlots(List.of("08:00"));
            medicines.add(medicine);
        }
        return drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.MEDICATION_BATCH, null, medicines, null)).id();
    }

    protected static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
