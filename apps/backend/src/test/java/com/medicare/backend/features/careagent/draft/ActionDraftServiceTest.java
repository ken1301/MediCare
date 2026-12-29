package com.medicare.backend.features.careagent.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;

class ActionDraftServiceTest extends CareAgentIntegrationTestBase {

    @Autowired
    private ActionDraftService drafts;
    @Autowired
    private ActionDraftRepository repository;

    @Test
    void medicineDraftLastsADayAndCarriesItsCheck() {
        ActionDraftResponse draft = create("Hapacol 250mg", null);

        assertEquals(ActionDraftStatus.PENDING, draft.status());
        assertEquals(profile.getId(), draft.profileId());
        assertEquals("Hapacol 250mg", draft.medications().get(0).getMedicineName());
        assertEquals("Hapacol 250mg", draft.check().items().get(0).medicineName());
        assertEquals(List.of(), draft.resultIds());
        Duration left = Duration.between(Instant.now(), draft.expiresAt());
        assertTrue(left.compareTo(Duration.ofHours(23)) > 0 && left.compareTo(Duration.ofHours(24)) <= 0);
        assertEquals(draft.check(), drafts.get(draft.id()).check());
    }

    @Test
    void followUpDraftKeepsItsDatesAndHasNoCheck() {
        var followUp = new FollowUpDraft(LocalDate.of(2026, 12, 24), LocalDate.of(2027, 1, 3));

        ActionDraftResponse draft = drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.FOLLOW_UP_BOOKING, null, null, followUp));

        assertEquals(followUp, drafts.get(draft.id()).followUp());
        assertNull(draft.check());
    }

    @Test
    void replacingAPendingDraftCancelsIt() {
        ActionDraftResponse first = create("Hapacol", null);

        ActionDraftResponse second = create("Hapacol 250mg", first.id());

        assertEquals(ActionDraftStatus.CANCELLED, drafts.get(first.id()).status());
        assertEquals(ActionDraftStatus.PENDING, second.status());
    }

    @Test
    void aSavedPrescriptionCannotBeReplaced() {
        ActionDraftResponse first = create("Hapacol", null);
        change(first.id(), draft -> draft.setStatus(ActionDraftStatus.CONFIRMED));
        long before = repository.count();

        var error = assertThrows(DuplicateResourceException.class, () -> create("Hapacol", first.id()));

        assertEquals("Đơn này đã được lưu.", error.getMessage());
        assertEquals(before, repository.count());
    }

    @Test
    void draftsOfAnotherPersonOrProfileCannotBeReplaced() {
        ActionDraftResponse first = create("Hapacol", null);
        HealthProfile other = profiles.saveAndFlush(HealthProfile.builder()
                .user(owner).fullName("Second profile").gender(Gender.OTHER).isChild(false).build());

        assertThrows(ResourceNotFoundException.class,
                () -> drafts.create(other.getId(), null, medicines("Hapacol", first.id())));

        var stranger = newUser();
        HealthProfile strangerProfile = profiles.saveAndFlush(HealthProfile.builder()
                .user(stranger).fullName("Stranger").gender(Gender.OTHER).isChild(false).build());
        signInAs(stranger);
        assertThrows(ResourceNotFoundException.class,
                () -> drafts.create(strangerProfile.getId(), null, medicines("Hapacol", first.id())));
        assertThrows(ResourceNotFoundException.class, () -> drafts.get(first.id()));
        assertThrows(ResourceNotFoundException.class, () -> drafts.cancel(first.id()));
        assertThrows(AccessDeniedException.class, () -> create("Hapacol", null));

        signInAs(owner);
        assertEquals(ActionDraftStatus.PENDING, drafts.get(first.id()).status());
    }

    @Test
    void losingWriteAccessBlocksReading() {
        ActionDraftResponse draft = create("Hapacol", null);
        profile.setUser(newUser());
        profile = profiles.saveAndFlush(profile);

        assertThrows(AccessDeniedException.class, () -> drafts.get(draft.id()));
    }

    @Test
    void cancellingTwiceIsFineButNotAfterSaving() {
        ActionDraftResponse draft = create("Hapacol", null);
        assertEquals(ActionDraftStatus.CANCELLED, drafts.cancel(draft.id()).status());
        assertEquals(ActionDraftStatus.CANCELLED, drafts.cancel(draft.id()).status());

        change(draft.id(), row -> row.setStatus(ActionDraftStatus.CONFIRMED));
        assertThrows(DuplicateResourceException.class, () -> drafts.cancel(draft.id()));
    }

    @Test
    void overdueDraftReadsAsExpired() {
        ActionDraftResponse draft = create("Hapacol", null);
        change(draft.id(), row -> row.setExpiresAt(Instant.now().minusSeconds(1)));

        ActionDraftResponse read = drafts.get(draft.id());

        assertEquals(ActionDraftStatus.EXPIRED, read.status());
        assertNull(read.check());
        assertEquals("Hapacol", read.medications().get(0).getMedicineName());
    }

    @Test
    void contentMustMatchTheType() {
        var followUp = new FollowUpDraft(null, null);
        var medicine = medicines("Hapacol", null).medications();
        for (CreateActionDraftRequest request : List.of(
                new CreateActionDraftRequest(null, null, medicine, null),
                new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH, null, null, null),
                new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH, null, List.of(), null),
                new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH, null, medicine, followUp),
                new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH, null,
                        Collections.nCopies(31, medicine.get(0)), null),
                new CreateActionDraftRequest(ActionDraftType.FOLLOW_UP_BOOKING, null, null, null),
                new CreateActionDraftRequest(ActionDraftType.FOLLOW_UP_BOOKING, null, medicine, followUp))) {
            assertThrows(BadRequestException.class, () -> drafts.create(profile.getId(), null, request));
        }
    }

    @Test
    void aMedicineAddedLaterChangesTheCheck() {
        ActionDraftResponse draft = create("Hapacol", null);
        medicine("Panadol", MedicationStatus.ACTIVE, null);

        ActionDraftResponse read = drafts.get(draft.id());

        assertNotNull(read.check());
        assertNotEquals(draft.check().checkHash(), read.check().checkHash());
    }

    private ActionDraftResponse create(String medicine, Long replaces) {
        return drafts.create(profile.getId(), null, medicines(medicine, replaces));
    }

    private void change(Long id, java.util.function.Consumer<ActionDraft> change) {
        ActionDraft draft = repository.findById(id).orElseThrow();
        change.accept(draft);
        repository.saveAndFlush(draft);
    }

    private static CreateActionDraftRequest medicines(String name, Long replaces) {
        return new CreateActionDraftRequest(ActionDraftType.MEDICATION_BATCH, replaces,
                List.of(CreateMedicationRequest.builder()
                        .medicineName(name)
                        .frequency(MedicationFrequency.ONCE_DAILY)
                        .timesPerDay(1)
                        .timeSlots(List.of("08:00"))
                        .startDate(LocalDate.of(2026, 12, 29))
                        .build()),
                null);
    }
}
