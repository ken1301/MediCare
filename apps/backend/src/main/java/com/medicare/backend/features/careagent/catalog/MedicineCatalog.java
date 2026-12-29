package com.medicare.backend.features.careagent.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The small medicine list shared with the app ({@code medicineCatalogData.json}). It is not a drug
 * database: a name that is missing here means "cannot be checked", never "no problem".
 */
@Component
public class MedicineCatalog {

    /**
     * Ingredients recognised in a name. {@code complete} is false when nothing was recognised, or
     * when one part of a combination such as "Paracetamol + Codein" was not.
     */
    public record Match(Set<String> ingredients, boolean complete) {}

    public record Group(String key, String label, Set<String> ingredients) {}

    private record Alias(List<String> words, Set<String> ingredients) {}

    private static final Pattern WORD_SEPARATOR = Pattern.compile("[\\s\\-–,;:()/+]+");
    private static final Pattern LONG_LETTERS = Pattern.compile("[a-z]{4}");
    private static final Pattern HAS_NAME = Pattern.compile("[a-z]{3}");
    /** "250mg/gói" is a strength per pack unit, not a second ingredient. */
    private static final Pattern PART_SEPARATOR = Pattern.compile(
            "\\+|/(?=\\s*[a-z])(?!\\s*(?:vien|goi|ong|ml|mg|mcg|g|lieu|nhat|giot|chai|lo|tuyp|lan|ngay)\\b)");

    private final List<Alias> aliases = new ArrayList<>();
    private final Set<String> ingredients = new LinkedHashSet<>();
    private final Map<String, Group> groups = new LinkedHashMap<>();

    public MedicineCatalog(ObjectMapper objectMapper) {
        JsonNode root;
        try (InputStream input = new ClassPathResource("medicine-catalog.json").getInputStream()) {
            root = objectMapper.readTree(input);
        } catch (IOException exception) {
            throw new UncheckedIOException("Medicine catalog could not be read", exception);
        }
        for (JsonNode entry : root.required("entries")) {
            Set<String> entryIngredients = strings(entry.required("ingredients"));
            ingredients.addAll(entryIngredients);
            for (String name : strings(entry.required("names"))) {
                aliases.add(new Alias(words(name), entryIngredients));
            }
        }
        for (String ingredient : ingredients) {
            aliases.add(new Alias(words(ingredient), Set.of(ingredient)));
        }
        for (JsonNode group : root.required("groups")) {
            String key = group.required("key").asText();
            groups.put(key, new Group(key, group.required("label").asText(),
                    strings(group.required("ingredients"))));
        }
    }

    public Match match(String medicineName) {
        if (medicineName == null || medicineName.isBlank()) {
            return new Match(Set.of(), false);
        }
        Set<String> found = new LinkedHashSet<>();
        boolean complete = true;
        for (String part : PART_SEPARATOR.split(fold(medicineName))) {
            List<String> partWords = words(part);
            boolean known = false;
            for (Alias alias : aliases) {
                if (contains(partWords, alias.words())) {
                    found.addAll(alias.ingredients());
                    known = true;
                }
            }
            if (!known && HAS_NAME.matcher(part).find()) {
                complete = false;
            }
        }
        return new Match(Set.copyOf(found), complete && !found.isEmpty());
    }

    public Set<String> groupKeysOf(String ingredient) {
        Set<String> keys = new LinkedHashSet<>();
        for (Group group : groups.values()) {
            if (group.ingredients().contains(ingredient)) {
                keys.add(group.key());
            }
        }
        return keys;
    }

    public List<Group> groups() {
        return List.copyOf(groups.values());
    }

    public boolean hasIngredient(String key) {
        return ingredients.contains(key);
    }

    public boolean hasGroup(String key) {
        return groups.containsKey(key);
    }

    /** The Vietnamese label shown to the user; falls back to the key for a retired group. */
    public String label(DrugAllergyKind kind, String key) {
        Group group = kind == DrugAllergyKind.GROUP ? groups.get(key) : null;
        return group == null ? key : group.label();
    }

    private static boolean contains(List<String> text, List<String> alias) {
        for (int start = 0; start + alias.size() <= text.size(); start++) {
            boolean same = true;
            for (int offset = 0; same && offset < alias.size(); offset++) {
                same = ocrLetters(text.get(start + offset)).equals(alias.get(offset));
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    /** OCR reads l as 1 and o as 0 inside long words; "B1" and "D3" keep their digits. */
    private static String ocrLetters(String word) {
        if (word.length() < 6 || !LONG_LETTERS.matcher(word).find()) {
            return word;
        }
        return word.replace('1', 'l').replace('0', 'o');
    }

    private static List<String> words(String value) {
        return Arrays.stream(WORD_SEPARATOR.split(fold(value))).filter(word -> !word.isEmpty()).toList();
    }

    private static String fold(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd');
    }

    private static Set<String> strings(JsonNode array) {
        Set<String> values = new LinkedHashSet<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }
}
