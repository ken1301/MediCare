package com.medicare.backend.features.careagent.agent.tool;

import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.BASIC_HEALTH;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.DOCTOR_AVAILABILITY;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.MEDICATION_LOG;
import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.MEDICATION_SCHEDULE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.agent.AgentToolName;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;

class AgentToolsIntegrationTest extends CareAgentIntegrationTestBase {

    private static final LocalDate TODAY = LocalDate.now(AgentDates.ZONE);
    private static final Set<AiChatDataCategory> ALL =
            EnumSet.of(BASIC_HEALTH, MEDICATION_SCHEDULE, MEDICATION_LOG, DOCTOR_AVAILABILITY);

    @Autowired
    private AgentToolbox toolbox;
    @Autowired
    private MedicationLogRepository logs;
    @Autowired
    private DoctorVerificationRepository verifications;
    @Autowired
    private DoctorVerificationAuditRepository verificationAudits;
    @Autowired
    private BookingRequestRepository bookings;
    @Autowired
    private ActionDraftService drafts;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void scheduleListsTheDaysDosesWithWhatIsRecorded() {
        Medication medicine = saved("Hapacol 500", MedicationStatus.ACTIVE);
        LocalDate yesterday = TODAY.minusDays(1);
        dose(medicine, yesterday, "08:00", MedicationLogStatus.TAKEN);
        dose(medicine, yesterday, "12:00", MedicationLogStatus.PENDING);
        dose(medicine, yesterday, "16:00", MedicationLogStatus.MISSED);
        dose(medicine, yesterday, "20:00", MedicationLogStatus.SKIPPED);
        dose(medicine, TODAY, "00:00", MedicationLogStatus.TAKEN);

        AgentToolResult result = run(ALL, "get_medication_schedule", Map.of("date", yesterday.toString()));

        JsonNode doses = json(result).get("doses");
        assertThat(doses.findValuesAsText("time")).containsExactly("08:00", "12:00", "16:00", "20:00");
        assertThat(doses.findValuesAsText("status"))
                .containsExactly("TAKEN", "NOT_RECORDED", "NOT_RECORDED", "SKIPPED");
        assertThat(doses.get(0).get("medicine").asText()).isEqualTo("Hapacol 500");
        assertThat(doses.get(0).get("dose").asText()).isEqualTo("2,5 ml");
        assertThat(result.plainSummary()).contains("Hapacol 500").contains("chưa ghi nhận").doesNotContain("quên");
        assertThat(result.doses())
                .containsExactly(new AgentToolResult.MedicineDose("Hapacol 500", "2,5 ml"));
    }

    @Test
    void midnightDoseBelongsToTheVietnamDay() {
        Medication medicine = saved("Midnight", MedicationStatus.ACTIVE);
        dose(medicine, TODAY.plusDays(1), "00:00", MedicationLogStatus.PENDING);

        assertThat(json(run(ALL, "get_medication_schedule", Map.of("date", TODAY.toString()))).get("doses")).isEmpty();
        JsonNode tomorrow = json(run(ALL, "get_medication_schedule",
                Map.of("date", TODAY.plusDays(1).toString()))).get("doses");
        assertThat(tomorrow.findValuesAsText("status")).containsExactly("UPCOMING");
    }

    @Test
    void scheduleWithoutDoseLogConsentHidesWhatWasTaken() {
        Medication medicine = saved("Hidden status", MedicationStatus.ACTIVE);
        dose(medicine, TODAY.minusDays(1), "08:00", MedicationLogStatus.TAKEN);

        AgentToolResult result = run(EnumSet.of(MEDICATION_SCHEDULE), "get_medication_schedule",
                Map.of("date", TODAY.minusDays(1).toString()));

        assertThat(json(result).get("doses").get(0).has("status")).isFalse();
        assertThat(result.plainSummary()).doesNotContain("đã");
    }

    @Test
    void scheduleOutsideTwoWeeksIsRefused() {
        assertInvalid(run(ALL, "get_medication_schedule", Map.of("date", TODAY.plusDays(15).toString())));
        assertInvalid(run(ALL, "get_medication_schedule", Map.of("date", TODAY.minusDays(15).toString())));
        assertInvalid(run(ALL, "get_medication_schedule", Map.of("date", "ngày mai")));
        assertInvalid(run(ALL, "get_medication_schedule", Map.of()));
        assertInvalid(run(ALL, "get_medication_schedule",
                Map.of("date", TODAY.toString(), "profileId", 7)));
    }

    @Test
    void medicineOfAnotherProfileNeverAppears() {
        User stranger = newUser();
        Medication other = medications.saveAndFlush(Medication.builder()
                .healthProfile(profiles.saveAndFlush(
                        com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                                .user(stranger).fullName("Stranger").isChild(false)
                                .gender(com.medicare.backend.features.auth.enums.Gender.OTHER).build()))
                .medicineName("Thuốc người khác").frequency(MedicationFrequency.DAILY)
                .startDate(TODAY.minusDays(9)).status(MedicationStatus.ACTIVE).build());
        dose(other, TODAY.minusDays(1), "08:00", MedicationLogStatus.TAKEN);

        assertThat(json(run(ALL, "get_medication_schedule",
                Map.of("date", TODAY.minusDays(1).toString()))).get("doses")).isEmpty();
        assertThat(json(run(ALL, "get_dose_history", Map.of("days", 14))).get("medicines")).isEmpty();
    }

    @Test
    void historyCountsEndedMedicinesAndNeverFutureDoses() {
        Medication ended = saved("Đã hết đợt", MedicationStatus.COMPLETED);
        dose(ended, TODAY.minusDays(2), "08:00", MedicationLogStatus.TAKEN);
        dose(ended, TODAY.minusDays(2), "20:00", MedicationLogStatus.PENDING);
        dose(ended, TODAY.minusDays(1), "08:00", MedicationLogStatus.MISSED);
        dose(ended, TODAY.minusDays(1), "20:00", MedicationLogStatus.SKIPPED);
        dose(ended, TODAY.plusDays(1), "08:00", MedicationLogStatus.PENDING);
        dose(ended, TODAY.minusDays(7), "08:00", MedicationLogStatus.TAKEN);

        AgentToolResult result = run(ALL, "get_dose_history", Map.of("days", 7));

        JsonNode medicine = json(result).get("medicines").get(0);
        assertThat(medicine.get("medicine").asText()).isEqualTo("Đã hết đợt");
        assertThat(medicine.get("taken").asInt()).isEqualTo(1);
        assertThat(medicine.get("notRecorded").asInt()).isEqualTo(2);
        assertThat(medicine.get("skipped").asInt()).isEqualTo(1);
        assertThat(result.plainSummary()).contains("chưa ghi nhận");
        for (Object bad : List.of(0, 15, "bảy", 2.5)) {
            assertInvalid(run(ALL, "get_dose_history", Map.of("days", bad)));
        }
    }

    @Test
    void doctorNameEmailAndIdNeverLeave() {
        String specialty = "Nhi " + unique();
        User doctor = doctor("Trần Văn Bí Mật", specialty, "Phòng khám Trần Văn Bí Mật");
        AgentToolContext context = context(ALL, null);

        AgentToolResult result = toolbox.run(context, "find_doctor_slots", slots(specialty));

        String sent = result.data().toString() + json(result);
        assertThat(json(result).get("doctors").get(0).get("doctorRef").asText()).isEqualTo("doctor_1");
        assertThat(json(result).get("doctors").get(0).get("specialty").asText()).isEqualTo(specialty);
        assertThat(sent).doesNotContain("Bí Mật").doesNotContain(doctor.getEmail()).doesNotContain("CERT-");
        assertThat(json(result).findValues("id")).isEmpty();
        assertThat(context.doctors().idOf("doctor_1")).contains(doctor.getId());
        assertThat(result.plainSummary()).contains("doctor_1").doesNotContain("Bí Mật");
    }

    @Test
    void fullShiftIsNotOffered() {
        String specialty = "Da liễu " + unique();
        User doctor = doctor("Doctor full", specialty, "Cơ sở A");
        LocalDate tomorrow = TODAY.plusDays(1);
        for (int index = 0; index < 10; index++) {
            bookings.saveAndFlush(BookingRequest.builder().patient(owner).doctor(doctor)
                    .requestType(BookingRequestType.OFFLINE_CLINIC).status(BookingStatus.APPROVED).note("x")
                    .scheduledAt(tomorrow.atTime(8, index).atZone(AgentDates.ZONE).toInstant()).build());
        }

        JsonNode shifts = json(run(ALL, "find_doctor_slots", Map.of("specialty", specialty,
                "fromDate", tomorrow.toString(), "toDate", tomorrow.toString())))
                .get("doctors").get(0).get("openShifts");

        assertThat(shifts.findValuesAsText("shift")).containsExactly("AFTERNOON");
        assertThat(shifts.findValuesAsText("date")).containsExactly(tomorrow.toString());
    }

    @Test
    void doctorRefsStayStableAcrossRuns() {
        String specialty = "Tim mạch " + unique();
        User first = doctor("First", specialty, "Cơ sở A");
        AgentToolContext context = new AgentToolContext(owner.getId(), profile.getId(), null, ALL, null,
                new DoctorRefs(List.of(987_654L, first.getId())), new ArrayList<>());
        User second = doctor("Second", specialty, "Cơ sở B");

        JsonNode doctors = json(toolbox.run(context, "find_doctor_slots", slots(specialty))).get("doctors");

        assertThat(doctors.findValuesAsText("doctorRef")).containsExactlyInAnyOrder("doctor_2", "doctor_3");
        assertThat(context.doctors().ids()).containsExactly(987_654L, first.getId(), second.getId());
        assertThat(context.doctors().idOf("doctor_9")).isEmpty();
        assertThat(context.doctors().idOf("bác sĩ 1")).isEmpty();
    }

    @Test
    void unknownSpecialtyListsRealOnesAndMatchingIgnoresAccents() {
        String code = unique();
        doctor("Matcher", "Nhi " + code, "Cơ sở A");

        assertThat(json(run(ALL, "find_doctor_slots", slots("NHI khoa " + code))).get("doctors")).hasSize(1);
        // "nhi" must not match "nhiễm": whole words only.
        doctor("Infectious", "Nhiễm " + code, "Cơ sở A");
        assertThat(json(run(ALL, "find_doctor_slots", slots("nhi " + code))).get("doctors")).hasSize(1);

        JsonNode none = json(run(ALL, "find_doctor_slots", slots("Phi hành gia")));
        assertThat(none.get("doctors")).isEmpty();
        assertThat(none.get("availableSpecialties").toString()).contains("Nhi " + code);
    }

    @Test
    void slotRangeStartsTomorrowAndCoversTwoWeeksAtMost() {
        assertInvalid(run(ALL, "find_doctor_slots",
                Map.of("fromDate", TODAY.toString(), "toDate", TODAY.plusDays(3).toString())));
        assertInvalid(run(ALL, "find_doctor_slots",
                Map.of("fromDate", TODAY.plusDays(1).toString(), "toDate", TODAY.plusDays(15).toString())));
        assertInvalid(run(ALL, "find_doctor_slots",
                Map.of("fromDate", TODAY.plusDays(3).toString(), "toDate", TODAY.plusDays(2).toString())));
        assertInvalid(run(ALL, "find_doctor_slots",
                Map.of("fromDate", TODAY.plusDays(58).toString(), "toDate", TODAY.plusDays(60).toString())));
    }

    @Test
    void prescriptionCheckReportsFindingsWithoutTheFreeTextNote() {
        profile.setAllergies("Dị ứng tôm, ghi chú riêng");
        profile = profiles.saveAndFlush(profile);
        saved("Panadol", MedicationStatus.ACTIVE);
        Long draftId = prescription("Hapacol 500", "Thuốc chưa rõ tên");

        AgentToolResult result = toolbox.run(context(ALL, draftId), "check_prescription", Map.of());

        assertThat(result.ok()).isTrue();
        assertThat(json(result).get("hasUncheckedAllergyNote").asBoolean()).isTrue();
        assertThat(json(result).toString()).doesNotContain("tôm");
        assertThat(json(result).findValuesAsText("code")).contains("DUPLICATE_ACTIVE", "UNKNOWN_MEDICINE");
        assertThat(result.plainSummary()).contains("bác sĩ hoặc dược sĩ");
    }

    @Test
    void withoutAPrescriptionThereIsNothingToCheck() {
        assertThat(code(run(ALL, "check_prescription", Map.of()))).isEqualTo("NO_PRESCRIPTION");
        Long draftId = prescription("Hapacol 500");
        drafts.cancel(draftId);
        assertThat(code(toolbox.run(context(ALL, draftId), "check_prescription", Map.of())))
                .isEqualTo("NO_PRESCRIPTION");
    }

    @Test
    void onlyConsentedToolsAreOfferedAndRun() {
        assertThat(toolbox.availableFor(context(EnumSet.of(MEDICATION_SCHEDULE), null)))
                .containsExactly(AgentToolName.GET_MEDICATION_SCHEDULE);
        assertThat(toolbox.availableFor(context(ALL, null)))
                .doesNotContain(AgentToolName.CHECK_PRESCRIPTION);
        assertThat(toolbox.availableFor(context(ALL, 5L))).contains(AgentToolName.CHECK_PRESCRIPTION);

        assertThat(code(run(EnumSet.of(MEDICATION_SCHEDULE), "get_dose_history", Map.of("days", 7))))
                .isEqualTo("TOOL_NOT_ALLOWED");
        assertThat(code(run(ALL, "delete_everything", Map.of()))).isEqualTo("TOOL_NOT_ALLOWED");
        assertThat(code(run(ALL, null, null))).isEqualTo("TOOL_NOT_ALLOWED");
    }

    @Test
    void losingWriteAccessStopsTheNextTool() {
        AgentToolContext context = context(ALL, null);
        assertThat(toolbox.run(context, "get_dose_history", Map.of("days", 7)).ok()).isTrue();

        signInAs(newUser());

        assertThatThrownBy(() -> toolbox.run(context, "get_dose_history", Map.of("days", 7)))
                .isInstanceOf(AccessDeniedException.class);
    }

    private AgentToolResult run(Set<AiChatDataCategory> categories, String tool, Map<String, Object> arguments) {
        return toolbox.run(context(categories, null), tool, arguments);
    }

    private AgentToolContext context(Set<AiChatDataCategory> categories, Long prescriptionDraftId) {
        return new AgentToolContext(owner.getId(), profile.getId(), null, categories, prescriptionDraftId,
                new DoctorRefs(List.of()), new ArrayList<>());
    }

    private static Map<String, Object> slots(String specialty) {
        return Map.of("specialty", specialty,
                "fromDate", TODAY.plusDays(1).toString(), "toDate", TODAY.plusDays(3).toString());
    }

    private JsonNode json(AgentToolResult result) {
        return mapper.valueToTree(result.data());
    }

    private String code(AgentToolResult result) {
        assertThat(result.ok()).isFalse();
        return json(result).get("code").asText();
    }

    private void assertInvalid(AgentToolResult result) {
        assertThat(code(result)).isEqualTo("INVALID_ARGUMENTS");
        assertThat(json(result).get("hint").asText()).isNotBlank();
    }

    private Medication saved(String name, MedicationStatus status) {
        return medications.saveAndFlush(Medication.builder()
                .healthProfile(profile).medicineName(name).frequency(MedicationFrequency.DAILY)
                .doseQuantity(new BigDecimal("2.500")).doseUnit(MedicineUnit.ML)
                .startDate(TODAY.minusDays(20)).status(status).build());
    }

    private void dose(Medication medicine, LocalDate day, String time, MedicationLogStatus status) {
        logs.saveAndFlush(MedicationLog.builder().medication(medicine).status(status)
                .scheduledTime(day.atTime(LocalTime.parse(time)).atZone(AgentDates.ZONE).toInstant()).build());
    }

    private User doctor(String name, String specialty, String facility) {
        User doctor = newUser();
        doctor.setRole(Role.DOCTOR);
        doctor.setFullName(name);
        doctor = users.saveAndFlush(doctor);
        DoctorCredentialTestFixtures.persistEligibleDoctor(verifications, verificationAudits, doctor,
                "CERT-" + unique(), specialty, facility);
        return doctor;
    }

    private Long prescription(String... names) {
        List<CreateMedicationRequest> medicines = new ArrayList<>();
        for (String name : names) {
            CreateMedicationRequest medicine = new CreateMedicationRequest();
            medicine.setMedicineName(name);
            medicine.setFrequency(MedicationFrequency.DAILY);
            medicine.setStartDate(TODAY);
            medicines.add(medicine);
        }
        return drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.MEDICATION_BATCH, null, medicines, null)).id();
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
