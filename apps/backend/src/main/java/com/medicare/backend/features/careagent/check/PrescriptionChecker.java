package com.medicare.backend.features.careagent.check;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.healthprofile.dto.DeclaredAllergy;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Fixed rules comparing reviewed medicines with declared allergies and current medicines. No AI and
 * no database access. Stored data is sorted first so the hash does not depend on query order.
 */
@Component
@RequiredArgsConstructor
public class PrescriptionChecker {

    private final MedicineCatalog catalog;
    private final ObjectMapper objectMapper;

    public PrescriptionCheckResult check(
            List<String> names,
            List<String> activeNames,
            DrugAllergyStatus status,
            List<DeclaredAllergy> allergies,
            String allergyNote) {
        List<Named> prescription = names.stream().map(this::named).toList();
        List<Named> active = activeNames.stream().distinct().sorted().map(this::named).toList();
        List<DeclaredAllergy> sortedAllergies = allergies.stream()
                .sorted(Comparator.comparing(DeclaredAllergy::kind).thenComparing(DeclaredAllergy::key))
                .toList();

        List<CheckItem> items = new ArrayList<>();
        for (int index = 0; index < prescription.size(); index++) {
            items.add(new CheckItem(index, prescription.get(index).name(),
                    findings(index, prescription, active, sortedAllergies)));
        }
        List<String> unchecked = active.stream()
                .filter(medicine -> !medicine.match().complete())
                .map(Named::name)
                .toList();
        PrescriptionCheckResult unsigned = new PrescriptionCheckResult(items, status, allergyNote, unchecked, null);
        return new PrescriptionCheckResult(items, status, allergyNote, unchecked, hash(unsigned));
    }

    private List<CheckFinding> findings(
            int index, List<Named> prescription, List<Named> active, List<DeclaredAllergy> allergies) {
        MedicineCatalog.Match match = prescription.get(index).match();
        TreeSet<String> ingredients = new TreeSet<>(match.ingredients());
        List<CheckFinding> findings = new ArrayList<>();
        for (DeclaredAllergy allergy : allergies) {
            for (String ingredient : ingredients) {
                boolean matches = allergy.kind() == DrugAllergyKind.INGREDIENT
                        ? allergy.key().equals(ingredient)
                        : catalog.groupKeysOf(ingredient).contains(allergy.key());
                if (matches) {
                    findings.add(new CheckFinding(CheckFindingCode.ALLERGY_MATCH, ingredient,
                            catalog.label(allergy.kind(), allergy.key()), List.of()));
                }
            }
        }
        List<Named> others = new ArrayList<>(prescription);
        others.remove(index);
        for (String ingredient : ingredients) {
            addDuplicate(findings, CheckFindingCode.DUPLICATE_ACTIVE, ingredient, active);
        }
        for (String ingredient : ingredients) {
            addDuplicate(findings, CheckFindingCode.DUPLICATE_IN_PRESCRIPTION, ingredient, others);
        }
        if (!match.complete()) {
            findings.add(new CheckFinding(CheckFindingCode.UNKNOWN_MEDICINE, null, null, List.of()));
        }
        return List.copyOf(findings);
    }

    private static void addDuplicate(
            List<CheckFinding> findings, CheckFindingCode code, String ingredient, List<Named> candidates) {
        List<String> same = candidates.stream()
                .filter(candidate -> candidate.match().ingredients().contains(ingredient))
                .map(Named::name)
                .toList();
        if (!same.isEmpty()) {
            findings.add(new CheckFinding(code, ingredient, null, same));
        }
    }

    private Named named(String name) {
        return new Named(name, catalog.match(name));
    }

    private String hash(PrescriptionCheckResult result) {
        try {
            byte[] content = objectMapper.writeValueAsString(result).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Prescription check could not be hashed", exception);
        }
    }

    private record Named(String name, MedicineCatalog.Match match) {}
}
