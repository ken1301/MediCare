package com.medicare.backend.features.careagent.check;

import static com.medicare.backend.features.careagent.check.CheckFindingCode.ALLERGY_MATCH;
import static com.medicare.backend.features.careagent.check.CheckFindingCode.DUPLICATE_ACTIVE;
import static com.medicare.backend.features.careagent.check.CheckFindingCode.DUPLICATE_IN_PRESCRIPTION;
import static com.medicare.backend.features.careagent.check.CheckFindingCode.UNKNOWN_MEDICINE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class PrescriptionCheckerTest {

    private static final DeclaredAllergy PENICILLIN = new DeclaredAllergy(DrugAllergyKind.GROUP, "penicillin");

    private final ObjectMapper json = new ObjectMapper();
    private final PrescriptionChecker checker = new PrescriptionChecker(new MedicineCatalog(json), json);

    @Test
    void groupAllergyMatchesMember() {
        var result = checker.check(List.of("Augmentin 625mg"), List.of(),
                DrugAllergyStatus.DECLARED, List.of(PENICILLIN), null);

        assertEquals(List.of(new CheckFinding(ALLERGY_MATCH, "amoxicillin", "Nhóm penicillin", List.of())),
                result.items().get(0).findings());
    }

    @Test
    void ingredientAllergyMatchesOnlyItself() {
        var cefalexin = new DeclaredAllergy(DrugAllergyKind.INGREDIENT, "cefalexin");
        assertEquals(List.of(), findings(List.of("Cefixim 200mg"), List.of(), List.of(cefalexin)));
        assertEquals(List.of(new CheckFinding(ALLERGY_MATCH, "cefalexin", "cefalexin", List.of())),
                findings(List.of("Cephalexin 500mg"), List.of(), List.of(cefalexin)));
    }

    @Test
    void penicillinAllergyDoesNotClaimCephalosporin() {
        assertEquals(List.of(), findings(List.of("Cefixim 200mg"), List.of(), List.of(PENICILLIN)));
    }

    @Test
    void sameIngredientAsActive() {
        assertEquals(List.of(new CheckFinding(DUPLICATE_ACTIVE, "paracetamol", null, List.of("Panadol"))),
                findings(List.of("Hapacol 250mg"), List.of("Panadol"), List.of()));
    }

    @Test
    void sameIngredientTwiceInPrescription() {
        var result = checker.check(List.of("Hapacol 250mg", "Panadol 500mg"), List.of(),
                DrugAllergyStatus.NONE, List.of(), null);

        assertEquals(List.of(new CheckFinding(
                        DUPLICATE_IN_PRESCRIPTION, "paracetamol", null, List.of("Panadol 500mg"))),
                result.items().get(0).findings());
        assertEquals(List.of(new CheckFinding(
                        DUPLICATE_IN_PRESCRIPTION, "paracetamol", null, List.of("Hapacol 250mg"))),
                result.items().get(1).findings());
    }

    @Test
    void partlyKnownCombinationKeepsBothFindings() {
        assertEquals(List.of(DUPLICATE_ACTIVE, UNKNOWN_MEDICINE),
                findings(List.of("Paracetamol 500mg + Codein 30mg"), List.of("Panadol"), List.of())
                        .stream().map(CheckFinding::code).toList());
    }

    @Test
    void unknownActiveMedicineIsReported() {
        var result = checker.check(List.of("Hapacol"), List.of("Thuốc lạ ABC", "Panadol", "Thuốc lạ ABC"),
                DrugAllergyStatus.NONE, List.of(), null);

        assertEquals(List.of("Thuốc lạ ABC"), result.uncheckedActiveMedicines());
    }

    @Test
    void hashIgnoresTheOrderOfStoredData() {
        var cefixim = new DeclaredAllergy(DrugAllergyKind.INGREDIENT, "cefixim");
        var first = checker.check(List.of("Hapacol", "Augmentin"), List.of("Panadol", "Tylenol", "X lạ", "Y lạ"),
                DrugAllergyStatus.DECLARED, List.of(PENICILLIN, cefixim), "ghi chú");
        var second = checker.check(List.of("Hapacol", "Augmentin"), List.of("Y lạ", "Tylenol", "X lạ", "Panadol"),
                DrugAllergyStatus.DECLARED, List.of(cefixim, PENICILLIN), "ghi chú");

        assertEquals(first, second);
        assertTrue(first.checkHash().matches("[0-9a-f]{64}"));
    }

    @Test
    void hashChangesWithEveryFactTheUserSees() {
        String base = hash(List.of(), DrugAllergyStatus.NONE, null);

        assertNotEquals(base, hash(List.of("Panadol"), DrugAllergyStatus.NONE, null));
        assertNotEquals(base, hash(List.of("Thuốc lạ ABC"), DrugAllergyStatus.NONE, null));
        assertNotEquals(base, hash(List.of(), DrugAllergyStatus.NOT_DECLARED, null));
        assertNotEquals(base, hash(List.of(), DrugAllergyStatus.NONE, "dị ứng hải sản"));
    }

    private String hash(List<String> active, DrugAllergyStatus status, String note) {
        return checker.check(List.of("Hapacol"), active, status, List.of(), note).checkHash();
    }

    private List<CheckFinding> findings(List<String> names, List<String> active, List<DeclaredAllergy> allergies) {
        return checker.check(names, active, DrugAllergyStatus.DECLARED, allergies, null).items().get(0).findings();
    }
}
