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
     * when any other word could be a second medicine, as in "Efferalgan Codeine".
     */
    public record Match(Set<String> ingredients, boolean complete) {}

    public record Group(String key, String label, Set<String> ingredients) {}

    private record Alias(List<String> words, Set<String> ingredients) {}

    /** Keeps the point of "12.5mg" but not the one of "1. Hapacol". */
    private static final Pattern WORD_SEPARATOR =
            Pattern.compile("(?:[^\\p{L}\\p{N}.]|\\.(?!\\d)|(?<!\\d)\\.)+");
    private static final Pattern LONG_LETTERS = Pattern.compile("[a-z]{4}");
    private static final Pattern STRENGTH =
            Pattern.compile("\\d[\\d.]*(?:mg|mcg|g|ml|l|iu|ui|vien|goi|ong|vi|v)?");
    /**
     * Words that never name a medicine. Anything not listed here makes a match incomplete, so a
     * missing word costs an extra "cannot be checked" and never a missed medicine.
     */
    private static final Set<String> NEUTRAL_WORDS = Set.of(
            "mg", "mcg", "g", "ml", "iu", "ui", "x", "va", "thuoc",
            "vien", "nen", "nang", "cung", "mem", "bao", "phim", "sui", "nhai", "ngam", "dan",
            "goi", "bot", "com", "pha", "hon", "dich", "dung", "siro", "si", "ro", "ho", "uong",
            "ong", "chai", "lo", "hop", "vi", "tuyp", "giot", "nhat", "xit", "lieu", "lan", "ngay",
            "besylat", "besylate", "axetil", "trihydrat", "trihydrate", "hcl");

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
        List<String> text = words(medicineName);
        boolean[] covered = new boolean[text.size()];
        Set<String> found = new LinkedHashSet<>();
        for (Alias alias : aliases) {
            if (cover(text, alias.words(), covered)) {
                found.addAll(alias.ingredients());
            }
        }
        boolean complete = !found.isEmpty();
        for (int index = 0; index < covered.length; index++) {
            String word = text.get(index);
            complete &= covered[index] || NEUTRAL_WORDS.contains(word) || STRENGTH.matcher(word).matches();
        }
        return new Match(Set.copyOf(found), complete);
    }

    /** Every name listed, folded, with its ingredients. */
    public Map<String, Set<String>> names() {
        Map<String, Set<String>> names = new LinkedHashMap<>();
        aliases.forEach(alias -> names.put(String.join(" ", alias.words()), alias.ingredients()));
        return names;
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

    /** Marks every place where the alias occurs. */
    private static boolean cover(List<String> text, List<String> alias, boolean[] covered) {
        boolean found = false;
        for (int start = 0; start + alias.size() <= text.size(); start++) {
            boolean same = true;
            for (int offset = 0; same && offset < alias.size(); offset++) {
                same = ocrLetters(text.get(start + offset)).equals(alias.get(offset));
            }
            if (same) {
                Arrays.fill(covered, start, start + alias.size(), true);
                found = true;
            }
        }
        return found;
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
