package com.medicare.backend.features.careagent.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.FollowUpBooking;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.medication.service.MedicationService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** How a follow-up draft becomes a booking request; saving medicines is covered with a real database. */
@ExtendWith(MockitoExtension.class)
class ActionDraftConfirmServiceTest {

    private static final Instant MORNING = Instant.parse("2027-01-03T02:00:00Z");

    @Mock
    private ActionDraftRepository drafts;
    @Mock
    private HealthProfileRepository profiles;
    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private PrescriptionCheckService checks;
    @Mock
    private MedicationService medicationService;
    @Mock
    private MedicationRepository medications;
    @Mock
    private BookingService bookings;
    @InjectMocks
    private ActionDraftConfirmService service;

    private ActionDraft draft;

    @BeforeEach
    void pendingFollowUp() {
        draft = ActionDraft.builder()
                .creatorUserId(3L).healthProfileId(7L).familyId(9L)
                .type(ActionDraftType.FOLLOW_UP_BOOKING)
                .status(ActionDraftStatus.PENDING)
                .payload(new ActionDraftPayload(null,
                        new FollowUpDraft(LocalDate.of(2026, 12, 24), LocalDate.of(2027, 1, 3))))
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        draft.setId(1L);
        User user = new User();
        user.setId(3L);
        lenient().when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        lenient().when(drafts.findByIdForUpdate(1L)).thenReturn(Optional.of(draft));
        lenient().when(profiles.findByIdForUpdateAndDeletedAtIsNull(7L)).thenReturn(Optional.of(new HealthProfile()));
        lenient().when(medications.findCurrentByHealthProfileId(eq(7L), any())).thenReturn(List.of(
                Medication.builder().medicineName("Hapacol").build(),
                Medication.builder().medicineName("Prospan").build()));
        lenient().when(bookings.createBookingRequest(any())).thenReturn(BookingResponse.builder().id(55L).build());
    }

    @Test
    void sendsAClinicRequestForTheDraftedPersonAndFamily() {
        ActionDraftResponse saved = confirm(BookingRequestType.OFFLINE_CLINIC, " Bé còn ho ", false);

        CreateBookingRequest sent = sent();
        assertTrue(sent.getClientRequestId().matches("[a-zA-Z0-9_-]{8,80}"));
        assertEquals(4L, sent.getDoctorId());
        assertEquals(7L, sent.getHealthProfileId());
        assertEquals(9L, sent.getFamilyId());
        assertEquals(MORNING, sent.getPreferredAt());
        assertEquals("Buổi sáng", sent.getPreferredTimeNote());
        assertEquals("Tái khám theo đơn ngày 24/12/2026.\nBé còn ho", sent.getNote());
        assertEquals(ActionDraftStatus.CONFIRMED, saved.status());
        assertEquals(List.of(55L), saved.resultIds());
    }

    @Test
    void onlineRequestNeverCarriesAnExactTime() {
        confirm(BookingRequestType.ONLINE_CHAT, null, false);

        assertNull(sent().getPreferredAt());
    }

    @Test
    void medicineNamesAreOnlySharedWhenAsked() {
        draft.setPayload(new ActionDraftPayload(null, new FollowUpDraft(null, null)));
        confirm(BookingRequestType.OFFLINE_CLINIC, null, false);
        assertEquals("Tái khám theo đơn thuốc đã quét.", sent().getNote());
        assertFalse(sent().getNote().contains("Hapacol"));
        verify(medications, never()).findCurrentByHealthProfileId(any(), any());
    }

    @Test
    void noteForAgentBookingDoesNotMentionAPrescription() {
        draft.setPayload(new ActionDraftPayload(null, new FollowUpDraft(null, LocalDate.of(2027, 1, 3),
                new BookingSuggestion(4L, BookingRequestType.OFFLINE_CLINIC, LocalDate.of(2027, 1, 3), "MORNING"))));
        confirm(BookingRequestType.OFFLINE_CLINIC, null, false);

        assertEquals("Yêu cầu khám soạn cùng trợ lý MediCare.", sent().getNote());
    }

    @Test
    void draftsSavedBeforeThisChangeStillOpen() throws Exception {
        var mapper = com.fasterxml.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        ActionDraftPayload old = mapper.readValue(
                "{\"followUp\":{\"prescriptionDate\":\"2026-12-24\",\"suggestedDate\":\"2027-01-03\"}}",
                ActionDraftPayload.class);

        assertEquals(new FollowUpDraft(LocalDate.of(2026, 12, 24), LocalDate.of(2027, 1, 3)), old.followUp());
        assertFalse(mapper.writeValueAsString(old).contains("suggestion"));
    }

    @Test
    void sharedMedicinesAreListedByName() {
        confirm(BookingRequestType.OFFLINE_CLINIC, null, true);

        assertEquals("Tái khám theo đơn ngày 24/12/2026.\nThuốc đang dùng: Hapacol; Prospan.", sent().getNote());
    }

    @Test
    void tooLongANoteIsRefusedInsteadOfCut() {
        assertThrows(BadRequestException.class,
                () -> confirm(BookingRequestType.OFFLINE_CLINIC, "a".repeat(1_990), false));

        verify(bookings, never()).createBookingRequest(any());
        assertEquals(ActionDraftStatus.PENDING, draft.getStatus());
    }

    @Test
    void bookingDetailsAreRequired() {
        assertThrows(BadRequestException.class,
                () -> service.confirm(1L, new ConfirmActionDraftRequest(null, null, null)));
    }

    private ActionDraftResponse confirm(BookingRequestType type, String message, boolean shareMedicines) {
        return service.confirm(1L, new ConfirmActionDraftRequest(null, null,
                new FollowUpBooking(4L, type, MORNING, "Buổi sáng", message, shareMedicines)));
    }

    private CreateBookingRequest sent() {
        ArgumentCaptor<CreateBookingRequest> request = ArgumentCaptor.forClass(CreateBookingRequest.class);
        verify(bookings).createBookingRequest(request.capture());
        return request.getValue();
    }
}
