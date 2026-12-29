package com.medicare.backend.features.healthprofile.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.dto.response.DrugAllergiesResponse;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.entity.HealthProfileDrugAllergy;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.repository.HealthProfileDrugAllergyRepository;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class DrugAllergyServiceTest {

    private static final DeclaredAllergy PENICILLIN = new DeclaredAllergy(DrugAllergyKind.GROUP, "penicillin");

    @Mock
    private HealthProfileRepository profiles;
    @Mock
    private HealthProfileDrugAllergyRepository allergies;
    @Mock
    private FamilySecurityUtil security;

    private final HealthProfile profile = HealthProfile.builder().fullName("Be Na").build();
    private DrugAllergyService service;

    @BeforeEach
    void setUp() {
        service = new DrugAllergyService(profiles, allergies, security, new MedicineCatalog(new ObjectMapper()));
        lenient().when(profiles.findByIdForUpdateAndDeletedAtIsNull(7L)).thenReturn(Optional.of(profile));
        lenient().when(allergies.saveAll(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void savesEachAllergyOnceWithItsLabel() {
        DrugAllergiesResponse response = service.update(7L,
                request(DrugAllergyStatus.DECLARED, List.of(PENICILLIN, PENICILLIN)));

        assertEquals(DrugAllergyStatus.DECLARED, profile.getDrugAllergyStatus());
        assertEquals(List.of(new DrugAllergiesResponse.Item(DrugAllergyKind.GROUP, "penicillin", "Nhóm penicillin")),
                response.items());
        verify(allergies).deleteAllForProfile(7L);
    }

    @Test
    void answeringNoneRemovesEarlierAllergies() {
        profile.setDrugAllergyStatus(DrugAllergyStatus.DECLARED);

        DrugAllergiesResponse response = service.update(7L, request(DrugAllergyStatus.NONE, List.of()));

        assertEquals(DrugAllergyStatus.NONE, response.status());
        assertEquals(List.of(), response.items());
        verify(allergies).deleteAllForProfile(7L);
    }

    @Test
    void rejectsAnswersThatContradictThemselves() {
        assertRejected(request(DrugAllergyStatus.DECLARED, List.of()));
        assertRejected(request(DrugAllergyStatus.DECLARED, null));
        assertRejected(request(DrugAllergyStatus.NONE, List.of(PENICILLIN)));
        assertRejected(request(DrugAllergyStatus.NOT_DECLARED, List.of(PENICILLIN)));
        assertRejected(request(null, List.of()));
    }

    @Test
    void rejectsKeysOutsideTheCatalog() {
        assertRejected(request(DrugAllergyStatus.DECLARED,
                List.of(new DeclaredAllergy(DrugAllergyKind.INGREDIENT, "penicillin"))));
        assertRejected(request(DrugAllergyStatus.DECLARED,
                List.of(new DeclaredAllergy(DrugAllergyKind.GROUP, null))));
        assertRejected(request(DrugAllergyStatus.DECLARED, List.of(new DeclaredAllergy(null, "penicillin"))));
        assertRejected(request(DrugAllergyStatus.DECLARED,
                IntStream.range(0, 51).mapToObj(index -> PENICILLIN).toList()));
    }

    @Test
    void viewOnlyCaregiverCannotChangeAnything() {
        doThrow(new AccessDeniedException("view only")).when(security).checkCanWriteHealthProfile(7L);

        assertThrows(AccessDeniedException.class,
                () -> service.update(7L, request(DrugAllergyStatus.NONE, List.of())));
        verifyNoInteractions(profiles, allergies);
    }

    @Test
    void readingNeedsReadPermissionOnly() {
        profile.setDrugAllergyStatus(DrugAllergyStatus.DECLARED);
        when(security.checkCanReadHealthProfile(7L)).thenReturn(profile);
        when(allergies.findAllByHealthProfileIdOrderByKindAscCatalogKeyAsc(7L)).thenReturn(List.of(
                HealthProfileDrugAllergy.builder().healthProfile(profile)
                        .kind(DrugAllergyKind.INGREDIENT).catalogKey("ibuprofen").build()));

        DrugAllergiesResponse response = service.get(7L);

        assertEquals("ibuprofen", response.items().get(0).label());
        verify(security, never()).checkCanWriteHealthProfile(any());
    }

    private void assertRejected(UpdateDrugAllergiesRequest request) {
        assertThrows(BadRequestException.class, () -> service.update(7L, request));
        verify(allergies, never()).deleteAllForProfile(any());
    }

    private static UpdateDrugAllergiesRequest request(DrugAllergyStatus status, List<DeclaredAllergy> items) {
        return new UpdateDrugAllergiesRequest(status, items);
    }
}
