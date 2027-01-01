package com.medicare.backend.features.careagent.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftConfirmService;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicineUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DraftToolsIntegrationTest extends AgentToolTestBase {

    @Autowired
    private ActionDraftConfirmService confirmations;

    @Test
    void draftCopiesReviewedMedicinesAndOnlyMovesDates() {
        CreateMedicationRequest first = medicine("Hapacol 500", TODAY, TODAY.plusDays(4));
        first.setDosage("1 viên sau ăn");
        first.setDoseQuantity(new BigDecimal("1.5"));
        first.setDoseUnit(MedicineUnit.TABLET);
        first.setTimesPerDay(2);
        first.setTimeSlots(List.of("08:00", "20:00"));
        first.setNotes("Ghi chú trên đơn");
        // Starts two days after the first medicine and has no end: both must stay that way.
        CreateMedicationRequest second = medicine("Vitamin C", TODAY.plusDays(2), null);
        Long prescription = drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.MEDICATION_BATCH, null, List.of(first, second), null)).id();
        AgentToolContext context = context(ALL, prescription);
        LocalDate start = TODAY.plusDays(3);

        AgentToolResult result = toolbox.run(context, "prepare_medication_draft",
                Map.of("startDate", start.toString()));

        ActionDraftResponse draft = drafts.get(context.createdDraftIds().get(0));
        assertThat(draft.status()).isEqualTo(ActionDraftStatus.PENDING);
        CreateMedicationRequest copy = draft.medications().get(0);
        assertThat(copy.getMedicineName()).isEqualTo("Hapacol 500");
        assertThat(copy.getDosage()).isEqualTo("1 viên sau ăn");
        assertThat(copy.getDoseQuantity()).isEqualByComparingTo("1.5");
        assertThat(copy.getDoseUnit()).isEqualTo(MedicineUnit.TABLET);
        assertThat(copy.getTimesPerDay()).isEqualTo(2);
        assertThat(copy.getTimeSlots()).containsExactly("08:00", "20:00");
        assertThat(copy.getNotes()).isEqualTo("Ghi chú trên đơn");
        assertThat(copy.getStartDate()).isEqualTo(start);
        assertThat(copy.getEndDate()).isEqualTo(start.plusDays(4));
        assertThat(draft.medications().get(1).getStartDate()).isEqualTo(start.plusDays(2));
        assertThat(draft.medications().get(1).getEndDate()).isNull();

        JsonNode sent = json(result);
        assertThat(sent.get("medicineCount").asInt()).isEqualTo(2);
        assertThat(sent.has("draftId")).isFalse();
        // Nobody declared drug allergies here, so the summary must say that not everything was checked.
        assertThat(result.plainSummary()).contains("xác nhận", "chưa đối chiếu được").doesNotContain("đã lưu");
        // The scan stays as it was until the whole turn succeeds.
        assertThat(drafts.get(prescription).status()).isEqualTo(ActionDraftStatus.PENDING);
        assertThat(medications.findAllByHealthProfileId(profile.getId())).isEmpty();
    }

    @Test
    void noPrescriptionMeansNoDraft() {
        AgentToolContext context = context(ALL, null);

        assertThat(code(toolbox.run(context, "prepare_medication_draft",
                Map.of("startDate", TODAY.toString())))).isEqualTo("NO_PRESCRIPTION");
        assertThat(context.createdDraftIds()).isEmpty();
        // The model cannot smuggle in medicines of its own.
        assertInvalid(toolbox.run(context(ALL, prescription("Hapacol 500")), "prepare_medication_draft",
                Map.of("startDate", TODAY.toString(), "medicines", List.of("Warfarin"))));
        assertInvalid(toolbox.run(context(ALL, prescription("Hapacol 500")), "prepare_medication_draft",
                Map.of("startDate", TODAY.minusDays(1).toString())));
    }

    @Test
    void aSavedPrescriptionIsNotPreparedAgain() {
        Long prescription = prescription("Hapacol 500");
        confirmations.confirm(prescription, new ConfirmActionDraftRequest(
                drafts.get(prescription).check().checkHash(), List.of(), null));

        assertThat(code(toolbox.run(context(ALL, prescription), "prepare_medication_draft",
                Map.of("startDate", TODAY.toString())))).isEqualTo("PRESCRIPTION_ALREADY_SAVED");
    }

    @Test
    void secondDraftReplacesTheFirstInTheSameRun() {
        AgentToolContext context = context(ALL, prescription("Hapacol 500"));
        toolbox.run(context, "prepare_medication_draft", Map.of("startDate", TODAY.toString()));
        toolbox.run(context, "prepare_medication_draft", Map.of("startDate", TODAY.plusDays(1).toString()));

        assertThat(context.createdDraftIds()).hasSize(2);
        assertThat(drafts.get(context.createdDraftIds().get(0)).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(drafts.get(context.createdDraftIds().get(1)).status()).isEqualTo(ActionDraftStatus.PENDING);
    }

    @Test
    void bookingDraftKeepsTheChosenDoctorDayAndShift() {
        User doctor = doctor("Bác sĩ Bí Mật", "Nhi", "Cơ sở A");
        AgentToolContext context = context(ALL, null);
        String ref = context.doctors().refFor(doctor.getId());
        LocalDate date = TODAY.plusDays(2);

        AgentToolResult result = toolbox.run(context, "prepare_booking_draft", Map.of("doctorRef", ref,
                "visitType", "OFFLINE_CLINIC", "date", date.toString(), "shift", "MORNING"));

        ActionDraftResponse draft = drafts.get(context.createdDraftIds().get(0));
        assertThat(draft.type()).isEqualTo(ActionDraftType.FOLLOW_UP_BOOKING);
        assertThat(draft.followUp().suggestion()).isEqualTo(new BookingSuggestion(
                doctor.getId(), BookingRequestType.OFFLINE_CLINIC, date, "MORNING"));
        assertThat(draft.followUp().suggestedDate()).isEqualTo(date);
        // The weekday makes a wrong day easy to notice.
        assertThat(result.plainSummary()).contains(AgentDates.weekday(date));
        assertThat(json(result).toString()).doesNotContain("Bí Mật").doesNotContain("doctorId");
        assertThat(bookings.findAll()).noneMatch(row -> row.getPatient().getId().equals(owner.getId()));

        toolbox.run(context, "prepare_booking_draft", Map.of("doctorRef", ref, "visitType", "ONLINE_CHAT"));
        assertThat(drafts.get(context.createdDraftIds().get(1)).followUp().suggestion())
                .isEqualTo(new BookingSuggestion(doctor.getId(), BookingRequestType.ONLINE_CHAT, null, null));
    }

    @Test
    void unknownDoctorOrMissingDayIsRefused() {
        User doctor = doctor("Doctor", "Nhi", "Cơ sở A");
        AgentToolContext context = context(ALL, null);
        String ref = context.doctors().refFor(doctor.getId());

        assertInvalid(toolbox.run(context, "prepare_booking_draft",
                Map.of("doctorRef", "doctor_7", "visitType", "ONLINE_CHAT")));
        assertInvalid(toolbox.run(context, "prepare_booking_draft",
                Map.of("doctorRef", ref, "visitType", "OFFLINE_CLINIC")));
        assertInvalid(toolbox.run(context, "prepare_booking_draft",
                Map.of("doctorRef", ref, "visitType", "OFFLINE_CLINIC",
                        "date", TODAY.toString(), "shift", "MORNING")));
        assertInvalid(toolbox.run(context, "prepare_booking_draft",
                Map.of("doctorRef", ref, "visitType", "HOME_VISIT")));

        doctor.setIsActive(false);
        users.saveAndFlush(doctor);
        assertThat(code(toolbox.run(context, "prepare_booking_draft",
                Map.of("doctorRef", ref, "visitType", "ONLINE_CHAT")))).isEqualTo("NOT_AVAILABLE");
        assertThat(context.createdDraftIds()).isEmpty();
    }

    @Test
    void fullShiftIsRejected() {
        User doctor = doctor("Doctor", "Nhi", "Cơ sở A");
        LocalDate date = TODAY.plusDays(1);
        for (int index = 0; index < 10; index++) {
            bookings.saveAndFlush(BookingRequest.builder().patient(owner).doctor(doctor)
                    .requestType(BookingRequestType.OFFLINE_CLINIC).status(BookingStatus.APPROVED).note("x")
                    .scheduledAt(date.atTime(8, index).atZone(AgentDates.ZONE).toInstant()).build());
        }
        AgentToolContext context = context(ALL, null);
        String ref = context.doctors().refFor(doctor.getId());

        assertThat(code(toolbox.run(context, "prepare_booking_draft", Map.of("doctorRef", ref,
                "visitType", "OFFLINE_CLINIC", "date", date.toString(), "shift", "MORNING"))))
                .isEqualTo("NOT_AVAILABLE");
        assertThat(toolbox.run(context, "prepare_booking_draft", Map.of("doctorRef", ref,
                "visitType", "OFFLINE_CLINIC", "date", date.toString(), "shift", "AFTERNOON")).ok()).isTrue();
    }

    private static CreateMedicationRequest medicine(String name, LocalDate start, LocalDate end) {
        CreateMedicationRequest medicine = new CreateMedicationRequest();
        medicine.setMedicineName(name);
        medicine.setFrequency(MedicationFrequency.DAILY);
        medicine.setStartDate(start);
        medicine.setEndDate(end);
        return medicine;
    }
}
