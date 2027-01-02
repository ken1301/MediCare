package com.medicare.backend.features.careagent.agent.tool;

import static com.medicare.backend.features.aichat.enums.AiChatDataCategory.MEDICATION_SCHEDULE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.careagent.agent.AgentReplyGuard;
import com.medicare.backend.features.careagent.agent.AgentToolName;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationLogStatus;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class AgentToolsIntegrationTest extends AgentToolTestBase {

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
    void asNeededMedicinesAreListedApartFromTheTimedDoses() {
        asNeeded("Paracetamol 150mg", TODAY.minusDays(3), null, MedicationStatus.ACTIVE);
        asNeeded("Ended last week", TODAY.minusDays(20), TODAY.minusDays(7), MedicationStatus.ACTIVE);
        asNeeded("Starts tomorrow", TODAY.plusDays(1), null, MedicationStatus.ACTIVE);
        asNeeded("Stopped", TODAY.minusDays(3), null, MedicationStatus.CANCELLED);

        AgentToolResult result = run(ALL, "get_medication_schedule", Map.of("date", TODAY.toString()));

        JsonNode data = json(result);
        assertThat(data.get("doses")).isEmpty();
        assertThat(data.get("asNeeded").findValuesAsText("medicine")).containsExactly("Paracetamol 150mg");
        assertThat(data.get("asNeeded").get(0).get("dose").asText()).isEqualTo("2,5 ml");
        assertThat(result.plainSummary()).contains("chỉ uống khi cần: Paracetamol 150mg 2,5 ml");
        String reply = "Paracetamol 150mg 2,5 ml chỉ uống khi cần, không có giờ cố định.";
        assertThat(said(result, reply)).isEqualTo(reply);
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
    void namesWithAStrengthSurviveTheReplyGuard() {
        dose(saved("Paracetamol 500mg", MedicationStatus.ACTIVE), TODAY.minusDays(1), "08:00",
                MedicationLogStatus.TAKEN);
        String history = "Paracetamol 500mg: đã ghi nhận uống 1 lần, chưa ghi nhận 0 lần.";
        assertThat(said(run(ALL, "get_dose_history", Map.of("days", 7)), history)).isEqualTo(history);

        saved("Thuốc lạ 20mg", MedicationStatus.ACTIVE);
        AgentToolResult check = toolbox.run(context(ALL, prescription("Hapacol 250mg")), "check_prescription", Map.of());
        String duplicate = "Hapacol 250mg trùng hoạt chất với Paracetamol 500mg đang dùng, hãy hỏi bác sĩ.";
        assertThat(said(check, duplicate)).isEqualTo(duplicate);
        String unchecked = "Chưa đối chiếu được Thuốc lạ 20mg đang dùng.";
        assertThat(said(check, unchecked)).isEqualTo(unchecked);
    }

    @Test
    void whatCouldNotBeCheckedIsAlwaysSaid() {
        profile.setAllergies("Dị ứng tôm");
        profile = profiles.saveAndFlush(profile);
        saved("Thuốc lạ", MedicationStatus.ACTIVE);

        String summary = toolbox.run(context(ALL, prescription("Hapacol 500")), "check_prescription", Map.of())
                .plainSummary();

        assertThat(summary).contains("chưa khai dị ứng thuốc", "Ghi chú dị ứng", "1 thuốc đang dùng")
                .doesNotContain("tôm").doesNotContain("chưa thấy điều cần lưu ý");
    }

    @Test
    void generalPracticeAndDermatologyAreNotTheSame() {
        String code = unique();
        doctor("Generalist", "Đa khoa " + code, "Cơ sở A");
        JsonNode none = json(run(ALL, "find_doctor_slots", slots("Da liễu " + code)));
        assertThat(none.get("doctors")).isEmpty();
        assertThat(none.get("availableSpecialties").toString()).contains("Đa khoa " + code);

        doctor("Skin", "Da liễu " + code, "Cơ sở B");
        assertThat(json(run(ALL, "find_doctor_slots", slots("Đa khoa " + code))).get("doctors")
                .findValuesAsText("specialty")).containsExactly("Đa khoa " + code);
        assertThat(json(run(ALL, "find_doctor_slots", slots("khoa da liễu " + code))).get("doctors")
                .findValuesAsText("specialty")).containsExactly("Da liễu " + code);
    }

    @Test
    void facilityNamedAfterATitledDoctorHidesTheName() {
        String specialty = "Nhi " + unique();
        doctor("Bác sĩ Lê Thị Kín", specialty, "Phòng khám Lê Thị Kín");

        AgentToolResult result = run(ALL, "find_doctor_slots", slots(specialty));

        assertThat(json(result).toString() + result.plainSummary()).doesNotContain("Kín");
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
    void theSummaryNamesEveryOpenShift() {
        String specialty = "Nhi " + unique();
        doctor("Lê Thị Kín", specialty, "Cơ sở A");
        LocalDate day = AgentDates.today().plusDays(1);

        // Shown to the user as it is when the model's next step fails.
        assertThat(run(ALL, "find_doctor_slots", slots(specialty)).plainSummary())
                .contains("còn chỗ sáng và chiều " + AgentDates.spoken(day) + ", sáng và chiều "
                        + AgentDates.spoken(day.plusDays(1)));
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
    void doctorsAlreadyTalkedAboutComeFirst() {
        String specialty = "Tim mạch " + unique();
        List<Long> ids = List.of(doctor("First", specialty, "Cơ sở A").getId(),
                doctor("Second", specialty, "Cơ sở B").getId(), doctor("Third", specialty, "Cơ sở C").getId());
        for (Long known : ids) {
            AgentToolContext context = new AgentToolContext(owner.getId(), profile.getId(), null, ALL, null,
                    new DoctorRefs(List.of(known)), new ArrayList<>());
            // "Đặt bác sĩ đầu tiên" must still mean the doctor of the previous answer after a new search.
            assertThat(json(toolbox.run(context, "find_doctor_slots", slots(specialty))).get("doctors")
                    .findValuesAsText("doctorRef")).startsWith("doctor_1");
        }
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
    void aMedicineAlreadyBeingTakenIsSaidInPlainWords() {
        saved("Hapacol 500", MedicationStatus.ACTIVE);
        String same = notes(prescription("hapacol 500"));
        assertThat(same).isEqualTo("Đang uống sẵn thuốc này.");

        saved("Panadol", MedicationStatus.ACTIVE);
        assertThat(notes(prescription("Hapacol 500"))).isEqualTo(
                "Đang uống sẵn thuốc này. Đang uống Panadol, cùng hoạt chất paracetamol.");
        assertThat(notes(prescription("Efferalgan"))).contains("Đang uống ").doesNotContain("thuốc này");
    }

    private String notes(Long draftId) {
        AgentToolResult result = toolbox.run(context(ALL, draftId), "check_prescription", Map.of());
        String note = String.join("|", json(result).findValuesAsText("note"));
        // What the server says must also pass its own check of the answer.
        assertThat(new AgentReplyGuard(new MedicineCatalog(new ObjectMapper()))
                .guard(note, List.of(), result.doses(), false, Set.of()).reply()).isEqualTo(note);
        return note;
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

    private void asNeeded(String name, LocalDate from, LocalDate to, MedicationStatus status) {
        Medication medicine = saved(name, status);
        medicine.setFrequency(com.medicare.backend.features.medication.enums.MedicationFrequency.AS_NEEDED);
        medicine.setStartDate(from);
        medicine.setEndDate(to);
        medications.saveAndFlush(medicine);
    }
}
