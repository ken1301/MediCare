package com.medicare.backend.features.careagent.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class ActionDraftConfirmIntegrationTest extends CareAgentIntegrationTestBase {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    @Autowired
    private ActionDraftService drafts;
    @Autowired
    private ActionDraftConfirmService confirmations;
    @Autowired
    private ActionDraftRepository repository;
    @Autowired
    private DrugAllergyService drugAllergies;
    @Autowired
    private FamilyRepository families;
    @Autowired
    private FamilyMemberRepository members;

    @Test
    void savesEveryMedicineOnceAndRepeatsTheAnswer() {
        ActionDraftResponse draft = create(valid("Hapacol"), valid("Siro Prospan"));

        ActionDraftResponse saved = confirm(draft);
        ActionDraftResponse again = confirm(draft);

        assertEquals(ActionDraftStatus.CONFIRMED, saved.status());
        assertEquals(List.of("Hapacol", "Siro Prospan"), savedNames());
        assertEquals(2, saved.resultIds().size());
        assertEquals(saved.resultIds(), again.resultIds());
        assertEquals(saved.resultIds(), drafts.get(draft.id()).resultIds());
        ActionDraft row = repository.findById(draft.id()).orElseThrow();
        assertNotNull(row.getConfirmedAt());
        assertEquals(draft.check(), row.getConfirmedCheck());
    }

    @Test
    void oneInvalidMedicineSavesNothing() {
        CreateMedicationRequest endsBeforeStart = valid("Siro Prospan");
        endsBeforeStart.setEndDate(TODAY.minusDays(3));
        ActionDraftResponse draft = create(valid("Hapacol"), endsBeforeStart);

        assertThrows(BadRequestException.class, () -> confirm(draft));

        assertEquals(List.of(), savedNames());
        assertEquals(ActionDraftStatus.PENDING, drafts.get(draft.id()).status());
    }

    @Test
    void twoConfirmationsAtOnceSaveOneSet() throws Exception {
        ActionDraftResponse draft = create(valid("Hapacol"), valid("Siro Prospan"));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ActionDraftResponse> first = executor.submit(() -> confirmOnThread(draft, start));
            Future<ActionDraftResponse> second = executor.submit(() -> confirmOnThread(draft, start));
            start.countDown();
            assertEquals(first.get(20, TimeUnit.SECONDS).resultIds(), second.get(20, TimeUnit.SECONDS).resultIds());
        } finally {
            executor.shutdownNow();
        }
        assertEquals(List.of("Hapacol", "Siro Prospan"), savedNames());
    }

    @Test
    void aMedicineAddedMeanwhileMustBeReviewedFirst() {
        ActionDraftResponse draft = create(valid("Hapacol"));
        medicine("Panadol", MedicationStatus.ACTIVE, null);

        var error = assertThrows(DuplicateResourceException.class, () -> confirm(draft));

        assertEquals("Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.", error.getMessage());
        assertEquals(List.of("Panadol"), savedNames());

        confirm(drafts.get(draft.id()));
        assertEquals(List.of("Hapacol", "Panadol"), savedNames());
    }

    @Test
    void anAllergyDeclaredMeanwhileMustBeReviewedAndAcknowledged() {
        ActionDraftResponse draft = create(valid("Hapacol"), valid("Augmentin"));
        drugAllergies.update(profile.getId(), new UpdateDrugAllergiesRequest(DrugAllergyStatus.DECLARED,
                List.of(new DeclaredAllergy(DrugAllergyKind.GROUP, "penicillin"))));
        assertThrows(DuplicateResourceException.class, () -> confirm(draft));

        String hash = drafts.get(draft.id()).check().checkHash();
        for (List<Integer> acknowledged : Arrays.asList(null, List.<Integer>of(), List.of(0))) {
            assertThrows(BadRequestException.class, () -> confirmations.confirm(draft.id(),
                    new ConfirmActionDraftRequest(hash, acknowledged, null)));
        }
        assertEquals(List.of(), savedNames());

        confirmations.confirm(draft.id(), new ConfirmActionDraftRequest(hash, List.of(1), null));
        assertEquals(List.of("Augmentin", "Hapacol"), savedNames());
    }

    @Test
    void losingFamilyRightsMeanwhileSavesNothing() {
        User headOfFamily = newUser();
        Family family = families.saveAndFlush(Family.builder().name("Family").owner(headOfFamily).build());
        FamilyMember membership = members.saveAndFlush(FamilyMember.builder()
                .family(family).user(owner).role(FamilyRole.ADMIN).build());
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .family(family).fullName("Child").gender(Gender.OTHER).isChild(true).build());
        ActionDraftResponse draft = create(valid("Hapacol"));
        membership.setRole(FamilyRole.MEMBER);
        members.saveAndFlush(membership);

        assertThrows(AccessDeniedException.class, () -> confirm(draft));

        assertEquals(List.of(), savedNames());
        assertEquals(ActionDraftStatus.PENDING, repository.findById(draft.id()).orElseThrow().getStatus());
    }

    @Test
    void onlyTheCreatorCanConfirmAnOpenDraft() {
        ActionDraftResponse draft = create(valid("Hapacol"));
        signInAs(newUser());
        assertThrows(ResourceNotFoundException.class, () -> confirm(draft));
        signInAs(owner);

        ActionDraft row = repository.findById(draft.id()).orElseThrow();
        row.setExpiresAt(Instant.now().minusSeconds(1));
        repository.saveAndFlush(row);
        assertThrows(DuplicateResourceException.class, () -> confirm(draft));

        ActionDraftResponse cancelled = create(valid("Hapacol"));
        drafts.cancel(cancelled.id());
        assertThrows(DuplicateResourceException.class, () -> confirm(cancelled));
        assertEquals(List.of(), savedNames());
    }

    private ActionDraftResponse confirmOnThread(ActionDraftResponse draft, CountDownLatch start) throws Exception {
        signInAs(owner);
        try {
            start.await(10, TimeUnit.SECONDS);
            return confirm(draft);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private ActionDraftResponse confirm(ActionDraftResponse draft) {
        return confirmations.confirm(draft.id(),
                new ConfirmActionDraftRequest(draft.check().checkHash(), List.of(), null));
    }

    private ActionDraftResponse create(CreateMedicationRequest... medicines) {
        return drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.MEDICATION_BATCH, null, List.of(medicines), null));
    }

    private List<String> savedNames() {
        return medications.findCurrentByHealthProfileId(profile.getId(), TODAY).stream()
                .map(Medication::getMedicineName).sorted().toList();
    }

    private static CreateMedicationRequest valid(String name) {
        return CreateMedicationRequest.builder()
                .medicineName(name)
                .dosage("1 viên")
                .frequency(MedicationFrequency.ONCE_DAILY)
                .timesPerDay(1)
                .timeSlots(List.of("08:00"))
                .startDate(TODAY)
                .endDate(TODAY.plusDays(4))
                .build();
    }
}
