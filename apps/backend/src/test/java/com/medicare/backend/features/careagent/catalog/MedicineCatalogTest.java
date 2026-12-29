package com.medicare.backend.features.careagent.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class MedicineCatalogTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final MedicineCatalog catalog = new MedicineCatalog(JSON);

    /** The same file is read by the app's Jest suite, so both sides recognise the same names. */
    static Stream<Arguments> sharedNames() throws IOException {
        Path file = Path.of(System.getProperty("user.dir"), "..", "..", "evals", "medicine-names.json").normalize();
        JsonNode rows = JSON.readTree(Files.readAllBytes(file));
        return StreamSupport.stream(rows.spliterator(), false).map(row -> {
            Set<String> ingredients = new HashSet<>();
            row.get("ingredients").forEach(value -> ingredients.add(value.asText()));
            return Arguments.of(row.get("name").asText(), ingredients);
        });
    }

    @ParameterizedTest
    @MethodSource("sharedNames")
    void matchesTheSameIngredientsAsTheApp(String name, Set<String> expected) {
        assertEquals(expected, catalog.match(name).ingredients());
    }

    @Test
    void unionsEveryListedPart() {
        MedicineCatalog.Match match = catalog.match("Paracetamol 325mg + Ibuprofen 200mg");
        assertEquals(Set.of("paracetamol", "ibuprofen"), match.ingredients());
        assertTrue(match.complete());
    }

    @Test
    void partlyKnownCombinationIsIncomplete() {
        MedicineCatalog.Match match = catalog.match("Paracetamol 500mg + Codein 30mg");
        assertEquals(Set.of("paracetamol"), match.ingredients());
        assertFalse(match.complete());
        assertFalse(catalog.match("Paracetamol/Tramadol 325mg").complete());
    }

    /** However the second medicine is written, an unlisted word means "not fully checked". */
    @ParameterizedTest
    @ValueSource(strings = {
        "Paracetamol 500mg, Codein 30mg", "Paracetamol 500mg - Codein 30mg", "Paracetamol (Codein)",
        "Paracetamol & Codein", "Paracetamol; Tramadol", "Paracetamol và Codein", "Paracetamol Codein",
        "Paracetamol 500mg/30mg Codein", "Efferalgan Codeine", "Panadol Extra", "Panadol Cold Flu",
        "Amoxicillin 500mg, Sulbactam", "Losartan HCT 50/12.5", "Telfast D", "Vitamin D3 K2"
    })
    void anyUnlistedWordMakesTheMatchIncomplete(String name) {
        MedicineCatalog.Match match = catalog.match(name);
        assertFalse(match.ingredients().isEmpty());
        assertFalse(match.complete());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Siro ho Prospan 100ml", "1. Hapacol 250mg (gói bột sủi)", "Paracetamol 500mg viên nén bao phim",
        "Vitamin D3 400IU", "Natri clorid 0,9%", "Losartan 12.5mg", "Paracetamol và Ibuprofen",
        "Amlodipin besylat 5mg", "Panadol 500mg hộp 10 vỉ x 12 viên", "PANADO1 500mg"
    })
    void strengthFormAndPackWordsStayComplete(String name) {
        assertTrue(catalog.match(name).complete());
    }

    @Test
    void ingredientNamesCountAsKnownParts() {
        assertTrue(catalog.match("Amoxicillin 500mg + Acid clavulanic 125mg").complete());
    }

    @Test
    void strengthsAndPackUnitsAreNotASecondMedicine() {
        assertTrue(catalog.match("Hapacol 250mg/gói").complete());
        assertTrue(catalog.match("Hapacol 250mg/viên nén").complete());
        assertTrue(catalog.match("Amoxicillin 250mg/5ml").complete());
        assertTrue(catalog.match("Augmentin 500mg + 125mg").complete());
    }

    @Test
    void unknownOrBlankIsIncomplete() {
        assertFalse(catalog.match("Thuốc lạ ABC").complete());
        assertFalse(catalog.match(" ").complete());
        assertFalse(catalog.match(null).complete());
        assertFalse(catalog.match("500mg").complete());
    }

    @Test
    void groupsOnlyNameIngredientsThatExist() {
        assertEquals(Set.of("penicillin"), catalog.groupKeysOf("amoxicillin"));
        assertEquals(Set.of(), catalog.groupKeysOf("paracetamol"));
        assertTrue(catalog.hasGroup("nsaid"));
        assertFalse(catalog.hasGroup("amoxicillin"));
        assertTrue(catalog.hasIngredient("amoxicillin"));
        assertFalse(catalog.hasIngredient("penicillin"));
        catalog.groups().forEach(group -> group.ingredients()
                .forEach(ingredient -> assertTrue(catalog.hasIngredient(ingredient), ingredient)));
        assertEquals("Nhóm penicillin", catalog.label(DrugAllergyKind.GROUP, "penicillin"));
        assertEquals("amoxicillin", catalog.label(DrugAllergyKind.INGREDIENT, "amoxicillin"));
    }
}
