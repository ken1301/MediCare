package com.medicare.backend.features.careagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.dto.request.UpdateDrugAllergiesRequest;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import com.medicare.backend.features.healthprofile.service.DrugAllergyService;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;

class CareAgentDataIntegrationTest extends CareAgentIntegrationTestBase {

    @Autowired
    private DrugAllergyService drugAllergies;
    @Autowired
    private PrescriptionCheckService checks;

    @Test
    void savingTheSameAllergyAgainKeepsOneRow() {
        assertEquals(DrugAllergyStatus.NOT_DECLARED, drugAllergies.get(profile.getId()).status());
        var penicillin = new DeclaredAllergy(DrugAllergyKind.GROUP, "penicillin");
        var ibuprofen = new DeclaredAllergy(DrugAllergyKind.INGREDIENT, "ibuprofen");

        drugAllergies.update(profile.getId(),
                new UpdateDrugAllergiesRequest(DrugAllergyStatus.DECLARED, List.of(penicillin)));
        drugAllergies.update(profile.getId(),
                new UpdateDrugAllergiesRequest(DrugAllergyStatus.DECLARED, List.of(penicillin, ibuprofen)));

        assertEquals(DrugAllergyStatus.DECLARED, drugAllergies.get(profile.getId()).status());
        assertEquals(List.of(penicillin, ibuprofen), drugAllergies.declared(profile.getId()));

        drugAllergies.update(profile.getId(), new UpdateDrugAllergiesRequest(DrugAllergyStatus.NONE, List.of()));
        assertEquals(List.of(), drugAllergies.declared(profile.getId()));
    }

    @Test
    void comparesOnlyWithMedicinesStillInUse() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        medicine("Panadol hết hôm qua", MedicationStatus.ACTIVE, today.minusDays(1));
        medicine("Panadol đã hủy", MedicationStatus.CANCELLED, null);
        medicine("Panadol đã xong", MedicationStatus.COMPLETED, today.plusDays(3));
        assertEquals(List.of(), findings("Hapacol"));

        medicine("Panadol hết hôm nay", MedicationStatus.ACTIVE, today);
        medicine("Tylenol lâu dài", MedicationStatus.ACTIVE, null);
        assertEquals(List.of("Panadol hết hôm nay", "Tylenol lâu dài"), findings("Hapacol"));
    }

    @Test
    void repeatsTheFreeTextAllergyNoteUnchanged() {
        assertNull(checks.check(profile.getId(), List.of("Hapacol")).allergyNote());
        profile.setAllergies("  ");
        profile = profiles.saveAndFlush(profile);
        assertNull(checks.check(profile.getId(), List.of("Hapacol")).allergyNote());
        profile.setAllergies("Dị ứng hải sản, kháng sinh");
        profile = profiles.saveAndFlush(profile);

        PrescriptionCheckResult result = checks.check(profile.getId(), List.of("Hapacol"));

        assertEquals("Dị ứng hải sản, kháng sinh", result.allergyNote());
        assertEquals(DrugAllergyStatus.NOT_DECLARED, result.allergyStatus());
    }

    @Test
    void someoneElseCannotCheckAgainstThisProfile() {
        signInAs(newUser());

        assertThrows(AccessDeniedException.class, () -> checks.check(profile.getId(), List.of("Hapacol")));
    }

    private List<String> findings(String name) {
        return checks.check(profile.getId(), List.of(name)).items().get(0).findings().stream()
                .flatMap(finding -> finding.otherMedicines().stream())
                .toList();
    }
}
