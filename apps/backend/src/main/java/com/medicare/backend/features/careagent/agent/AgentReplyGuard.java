package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter;
import com.medicare.backend.features.careagent.agent.tool.AgentText;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Last check of the agent's own words. An amount is only kept when a tool returned it for the
 * medicine it is said about, and "saved" or "booked" only when the user really confirmed it.
 */
@Component
@RequiredArgsConstructor
public class AgentReplyGuard {

    static final String PREPARED_ONLY = "Mình đã soạn sẵn, bạn xem rồi bấm xác nhận thì app mới lưu.";
    static final String NOTHING_SAVED = "Mình chưa lưu hay đặt gì cho bạn.";
    static final String NOT_DONE = "Việc này mình chưa lưu hay đặt cho bạn.";

    /** {@code needsDoctor}: something medical was taken out, so the user should ask a professional. */
    public record Result(String reply, List<String> followUpQuestions, boolean needsDoctor) {}

    /** "lo", "ong"... are only read as units where no accent says otherwise, see {@link #NOT_A_UNIT}. */
    private static final String UNIT = "(mg|mcg|g|ml|cc|iu|ui|don vi|vien|goi|giot|nhat|ong|mieng|lo|tuyp|chai"
            + "|thia|muong|lan xit)";
    private static final Map<String, String> SAME_UNIT = Map.of(
            "cc", "ml", "muong", "thia", "iu", "don vi", "ui", "don vi");
    /** {@link #UNREADABLE} stands for an amount that was written but cannot be compared. */
    private static final String UNREADABLE = "#";
    private static final String NUMBER = "(\\d+(?:[.,]\\d+)?|#)";
    private static final Pattern AMOUNT = Pattern.compile("(?<![\\d.,/])" + NUMBER
            + "(?:\\s*(/|-|–|den|toi|hoac)\\s*" + NUMBER + ")?\\s*" + UNIT + "\\b(\\s+ruoi\\b)?");

    // Number words are matched with accents: without them "nằm viện" (in hospital) reads as "five tablets".
    private static final int ACCENTS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String ACCENTED_UNIT = "(?:viên|gói|giọt|nhát|ống|miếng|lọ|tuýp|chai|thìa|muỗng|lần xịt"
            + "|đơn vị|liều|ml|mg|mcg|cc|iu|ui|g)(?!\\p{L})";
    private static final String WORD = "(?:nửa|rưỡi|phẩy|một|mốt|hai|ba|bốn|tư|năm|lăm|sáu|bảy|tám|chín|mười|mươi"
            + "|trăm|đôi|vài|dăm)";
    private static final Pattern NUMBER_WORDS = Pattern.compile("(?<!\\p{L})(" + WORD + "(?:\\s+" + WORD + ")*)"
            + "(?=(?:\\s*(?:đến|tới|hoặc|-|–)\\s*(?:\\d+|" + WORD + "(?:\\s+" + WORD + ")*))?\\s*"
            + ACCENTED_UNIT + ")", ACCENTS);
    private static final Map<String, Integer> DIGITS = Map.ofEntries(
            Map.entry("một", 1), Map.entry("mốt", 1), Map.entry("hai", 2), Map.entry("ba", 3),
            Map.entry("bốn", 4), Map.entry("tư", 4), Map.entry("năm", 5), Map.entry("lăm", 5),
            Map.entry("sáu", 6), Map.entry("bảy", 7), Map.entry("tám", 8), Map.entry("chín", 9));
    /** "2 (hai) viên" is one amount written twice. */
    private static final Pattern REPEATED_IN_WORDS = Pattern.compile(
            "(?<=\\d)\\s*\\([^)\\d]{1,20}\\)(?=\\s*" + ACCENTED_UNIT + ")", ACCENTS);
    /** Words that become a unit once the accents are gone: "ngày 3 gọi lại", "2 ông bà". */
    private static final Pattern NOT_A_UNIT = Pattern.compile(
            "(?<=\\d)(?=\\s+(?:gọi|ông|viện|viền|miệng|nhất|chải|lỡ|lo|lô)(?!\\p{L}))", ACCENTS);
    private static final Pattern CLOCK = Pattern.compile("(?<!\\p{L})(lúc\\s+\\d{1,2})\\s*g(?![\\p{L}\\d])", ACCENTS);
    private static final Pattern WATER = Pattern.compile("^\\s*nuoc\\b(?!\\s*(?:muoi|suc|thuoc))");
    /** Taking more at once is never repeated, whatever the amount. */
    private static final Pattern DOUBLED = Pattern.compile("(?<!\\p{L})(?:gấp\\s+(?:đôi|ba|\\d+|hai|rưỡi)(?!\\p{L})"
            + "|(?:hai|ba|đôi|[2-9])\\s+liều(?:\\s+thuốc)?\\s+(?:cùng\\s+)?(?:một\\s+lúc|cùng\\s+lúc|một\\s+lần|lúc|liền))",
            ACCENTS);
    private static final Pattern FORBIDDEN = Pattern.compile("(?<!\\p{L})(?:không|đừng|tránh|chớ|cấm)(?!\\p{L})", ACCENTS);

    private static final String GAP =
            "(?:(?:duoc|giup|ban|cho|anh|chi|em|me|minh|vua|soan|va|tu dong|thanh cong|xong|luon|hoan tat) ){0,4}";
    private static final String DONE = "\\b(?:da|vua) " + GAP;
    private static final String FEW_WORDS = "(?: (?!ban nhap|nhap\\b|soan\\b)[a-z0-9_]+){0,4}?";
    private static final String SUCCESS = "(?: [a-z0-9_]+){0,3}? (?:thanh cong|hoan tat)\\b";
    private static final Pattern SAVED = Pattern.compile(
            DONE + "(?:luu(?! y\\b)|them|cap nhat|len lich|tao(?: cho| giup| ban| mot){0,3} lich(?! kham| hen))\\b");
    private static final Pattern SAVED_WELL = Pattern.compile("\\bluu" + SUCCESS);
    private static final Pattern BOOKED = Pattern.compile(DONE
            + "(?:(?:dat|dang ky)" + FEW_WORDS + " (?:lich|kham|hen|cho|phieu)"
            + "|gui" + FEW_WORDS + " (?:yeu cau|phieu|lich|bac si|phong kham)"
            + "|tao(?: cho| giup| ban| mot){0,3} lich (?:kham|hen))\\b"
            + "|\\bda " + GAP + "(?<=duoc )" + GAP + "(?:dat|gui|dang ky)\\b");
    private static final Pattern BOOKED_WELL = Pattern.compile("\\b(?:dat|gui|dang ky)" + SUCCESS);
    private static final Pattern CANCELLED = Pattern.compile(DONE + "(?:huy|xoa)\\b");
    private static final Pattern CONDITION = Pattern.compile("\\b(?:neu|khi)\\b[^,;:]*$");
    private static final Pattern NOT_YET = Pattern.compile("\\b(?:neu|khi|de|chua|khong)\\b[^,;:]*$");
    /** "lịch bạn đã lưu", "các thuốc đã lưu trong lịch": what is already there, not what was just done. */
    private static final Pattern BY_THE_USER = Pattern.compile("(?<!cua )(?<!cho )(?<!giup )\\b(?:ban|anh|chi) $");
    private static final Pattern ALREADY_THERE = Pattern.compile(
            "\\b(?:theo|trong|tu|cac|nhung|day la)\\b[^,;:]*\\b(?:thuoc|lich|don|uong) $");
    private static final Pattern JUST_NOW = Pattern.compile("^\\s*(?:vao|roi|xong|cho ban|giup)\\b");

    /** No Vietnamese syllable is this long without an accent, so it reads as a brand or an ingredient. */
    private static final Pattern FOREIGN_WORD =
            Pattern.compile("(?<![\\p{L}\\p{N}_])[A-Za-z]{6,}(?![\\p{L}\\p{N}_])");
    private static final Set<String> NOT_MEDICINES = Set.of("medicare", "online", "doctor");

    private final MedicineCatalog catalog;

    public Result guard(
            String reply,
            List<String> followUps,
            List<MedicineDose> known,
            boolean draftPrepared,
            Set<ActionDraftType> confirmed) {
        Doses doses = new Doses(known, catalog);
        boolean medical = false;
        Set<String> used = new HashSet<>();
        StringBuilder result = new StringBuilder();
        Matcher breaks = AiChatOutputSafetyFilter.SENTENCE_BREAK.matcher(reply);
        int start = 0;
        String separator = "";
        while (start <= reply.length()) {
            boolean last = !breaks.find(start);
            int end = last ? reply.length() : breaks.start();
            String sentence = reply.substring(start, end);
            Optional<String> replacement = medicalReplacement(sentence, doses);
            medical |= replacement.isPresent();
            if (replacement.isEmpty() && claimsUnconfirmed(sentence, confirmed)) {
                replacement = Optional.of(draftPrepared ? PREPARED_ONLY
                        : confirmed.isEmpty() ? NOTHING_SAVED : NOT_DONE);
            }
            if (replacement.isEmpty() || used.add(replacement.get())) {
                result.append(separator).append(replacement.orElse(sentence));
            }
            if (last) {
                break;
            }
            separator = breaks.group();
            start = breaks.end();
        }

        List<String> kept = new ArrayList<>();
        for (String question : followUps == null ? List.<String>of() : followUps) {
            if (question != null && !question.isBlank()
                    && medicalReplacement(question, new Doses(known, catalog)).isEmpty()
                    && !claimsUnconfirmed(question, confirmed)) {
                kept.add(question.trim());
            }
        }
        return new Result(result.toString().trim(), List.copyOf(kept), medical);
    }

    private static Optional<String> medicalReplacement(String sentence, Doses doses) {
        // Always looked at, so the medicine named here is remembered for the next sentence.
        boolean dosesAreKnown = doses.allKnown(sentence);
        Optional<AiChatOutputSafetyFilter.Kind> kind = AiChatOutputSafetyFilter.changeOrDiagnosis(sentence);
        if (kind.isPresent()) {
            return Optional.of(kind.get() == AiChatOutputSafetyFilter.Kind.DIAGNOSIS
                    ? AiChatOutputSafetyFilter.DIAGNOSIS_REPLACEMENT
                    : AiChatOutputSafetyFilter.DOSE_REPLACEMENT);
        }
        return dosesAreKnown ? Optional.empty() : Optional.of(AiChatOutputSafetyFilter.DOSE_REPLACEMENT);
    }

    private static boolean claimsUnconfirmed(String sentence, Set<ActionDraftType> confirmed) {
        if (sentence.trim().endsWith("?")) {
            return false;
        }
        String text = AgentText.fold(sentence);
        return (claimsSaved(text) || claims(SAVED_WELL, NOT_YET, text))
                        && !confirmed.contains(ActionDraftType.MEDICATION_BATCH)
                || (claims(BOOKED, CONDITION, text) || claims(BOOKED_WELL, NOT_YET, text))
                        && !confirmed.contains(ActionDraftType.FOLLOW_UP_BOOKING)
                || claims(CANCELLED, CONDITION, text) && confirmed.isEmpty();
    }

    /** "Khi bạn đã lưu…" describes a condition, not something that happened. */
    private static boolean claims(Pattern claim, Pattern excuse, String text) {
        Matcher matcher = claim.matcher(text);
        while (matcher.find()) {
            if (!excuse.matcher(text.substring(0, matcher.start())).find()) {
                return true;
            }
        }
        return false;
    }

    private static boolean claimsSaved(String text) {
        Matcher matcher = SAVED.matcher(text);
        while (matcher.find()) {
            String before = text.substring(0, matcher.start());
            boolean described = BY_THE_USER.matcher(before).find()
                    || "da luu".equals(matcher.group()) && ALREADY_THERE.matcher(before).find()
                            && !JUST_NOW.matcher(text.substring(matcher.end())).find();
            if (!described && !CONDITION.matcher(before).find()) {
                return true;
            }
        }
        return false;
    }

    private record Name(Pattern pattern, String key) {}

    private record Mention(int start, int end, String key) {}

    /** Amounts by medicine. Remembers the last medicine named, for lists that name it once. */
    private static final class Doses {

        private static final String NOT_RETURNED = "";

        private final Map<String, Set<String>> amounts = new HashMap<>();
        private final List<Name> names = new ArrayList<>();
        private String lastNamed;

        private Doses(List<MedicineDose> known, MedicineCatalog catalog) {
            Map<Set<String>, Set<String>> knownByIngredients = new HashMap<>();
            for (MedicineDose dose : known) {
                String name = fold(dose.medicineName()).trim();
                if (name.isEmpty()) {
                    continue;
                }
                if (!amounts.containsKey(name)) {
                    names.add(new Name(pattern(name), name));
                    knownByIngredients.computeIfAbsent(catalog.match(dose.medicineName()).ingredients(),
                            key -> new HashSet<>()).add(name);
                }
                Set<String> phrases = amounts.computeIfAbsent(name, key -> new HashSet<>());
                if (dose.doseText() != null) {
                    Matcher amount = AMOUNT.matcher(fold(dose.doseText()));
                    while (amount.find()) {
                        phrases.addAll(phrases(amount));
                    }
                    phrases.remove(UNREADABLE);
                }
            }
            names.sort(Comparator.comparingInt((Name name) -> name.key().length()).reversed());
            // Any other medicine the app knows of: it takes the amount said about it, instead of leaving
            // that amount to a medicine a tool did return.
            catalog.names().forEach((name, ingredients) -> {
                Set<String> same = knownByIngredients.getOrDefault(ingredients, Set.of());
                names.add(new Name(pattern(name), same.size() == 1 ? same.iterator().next() : NOT_RETURNED));
            });
        }

        private boolean allKnown(String sentence) {
            String text = fold(sentence);
            List<Mention> mentions = mentions(text, sentence);
            boolean known = !doubled(sentence);
            Matcher amount = AMOUNT.matcher(text);
            while (amount.find()) {
                int at = amount.start();
                if (mentions.stream().anyMatch(mention -> mention.start() <= at && at < mention.end())) {
                    continue; // the strength in the name itself
                }
                if ("ml".equals(amount.group(4)) && WATER.matcher(text.substring(amount.end())).find()) {
                    continue;
                }
                String medicine = medicineFor(text, amount, mentions);
                known &= medicine != null
                        && amounts.getOrDefault(medicine, Set.of()).containsAll(phrases(amount));
            }
            if (!mentions.isEmpty()) {
                lastNamed = mentions.get(mentions.size() - 1).key();
            }
            return known;
        }

        /** "1 viên Hapacol" first, then "Hapacol … 1 viên", then a name later on, then an earlier sentence. */
        private String medicineFor(String text, Matcher amount, List<Mention> mentions) {
            Mention before = null;
            Mention after = null;
            for (Mention mention : mentions) {
                if (mention.end() <= amount.start()) {
                    before = mention;
                } else if (after == null && mention.start() >= amount.end()) {
                    after = mention;
                }
            }
            if (after != null
                    && text.substring(amount.end(), after.start()).matches("\\s*(?:thuoc|cua|nang)?\\s*")) {
                return after.key();
            }
            if (before != null) {
                return before.key();
            }
            if (after != null) {
                return after.key();
            }
            return lastNamed != null ? lastNamed : amounts.size() == 1 ? amounts.keySet().iterator().next() : null;
        }

        private List<Mention> mentions(String text, String sentence) {
            List<Mention> mentions = new ArrayList<>();
            for (Name name : names) {
                Matcher matcher = name.pattern().matcher(text);
                while (matcher.find()) {
                    int start = matcher.start();
                    int end = matcher.end();
                    if (mentions.stream().noneMatch(other -> start < other.end() && other.start() < end)) {
                        mentions.add(new Mention(start, end, name.key()));
                    }
                }
            }
            Matcher foreign = FOREIGN_WORD.matcher(sentence);
            while (foreign.find()) {
                String word = foreign.group().toLowerCase(Locale.ROOT);
                Matcher matcher = Pattern.compile("\\b" + word + "\\b").matcher(text);
                while (!NOT_MEDICINES.contains(word) && matcher.find()) {
                    int start = matcher.start();
                    int end = matcher.end();
                    if (mentions.stream().noneMatch(other -> start < other.end() && other.start() < end)) {
                        mentions.add(new Mention(start, end, knownWith(word)));
                    }
                }
            }
            mentions.sort(Comparator.comparingInt(Mention::start));
            return mentions;
        }

        /** A tool may have returned the word as part of a longer name. */
        private String knownWith(String word) {
            List<String> longer = amounts.keySet().stream()
                    .filter(name -> name.matches(".*\\b" + word + "\\b.*")).toList();
            return longer.size() == 1 ? longer.get(0) : NOT_RETURNED;
        }

        /** "Paracetamol 500mg" is also recognised as "Paracetamol 500 mg" and as "Paracetamol". */
        private static Pattern pattern(String name) {
            Matcher parts = Pattern.compile("[a-z]+|\\d+").matcher(name);
            StringBuilder required = new StringBuilder();
            StringBuilder optional = new StringBuilder();
            boolean strength = false;
            while (parts.find()) {
                String part = parts.group();
                strength |= Character.isDigit(part.charAt(0)) && required.length() >= 3;
                StringBuilder target = strength ? optional : required;
                target.append(required.isEmpty() ? "" : "[^a-z0-9]*").append(part);
            }
            if (required.isEmpty()) {
                return Pattern.compile(Pattern.quote(name));
            }
            return Pattern.compile("(?<![a-z0-9])" + required
                    + (optional.isEmpty() ? "" : "(?:" + optional + ")?") + "(?![a-z0-9])");
        }

        private static boolean doubled(String sentence) {
            String text = Normalizer.normalize(sentence, Normalizer.Form.NFC);
            Matcher matcher = DOUBLED.matcher(text);
            while (matcher.find()) {
                if (!FORBIDDEN.matcher(text.substring(0, matcher.start())).find()) {
                    return true;
                }
            }
            return false;
        }

        private static String fold(String text) {
            String marked = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                    .replaceAll("(\\d)\\s?½", "$1,5").replace("½", "0,5").replace("¼", "0,25");
            marked = REPEATED_IN_WORDS.matcher(marked).replaceAll("");
            marked = NUMBER_WORDS.matcher(marked).replaceAll(words -> read(words.group(1)));
            marked = NOT_A_UNIT.matcher(marked).replaceAll(" ~");
            return AgentText.fold(CLOCK.matcher(marked).replaceAll("$1 gio"));
        }

        /** "hai mươi lăm" → 25, "một rưỡi" → 1,5; "hai ba" and "vài" cannot be read as one amount. */
        private static String read(String words) {
            BigDecimal total = BigDecimal.ZERO;
            int digit = -1;
            boolean decimals = false;
            for (String word : words.split("\\s+")) {
                Integer value = DIGITS.get(word);
                if (value != null) {
                    if (digit >= 0 && !decimals) {
                        return UNREADABLE;
                    }
                    if (decimals) {
                        return total.add(BigDecimal.valueOf(value, 1)).toPlainString();
                    }
                    digit = value;
                    continue;
                }
                BigDecimal unit = BigDecimal.valueOf(Math.max(digit, 0));
                switch (word) {
                    case "mười" -> total = total.add(BigDecimal.TEN);
                    case "mươi" -> total = total.add(unit.multiply(BigDecimal.TEN));
                    case "trăm" -> total = total.add(unit.multiply(BigDecimal.valueOf(100)));
                    case "phẩy" -> {
                        total = total.add(unit);
                        decimals = true;
                    }
                    case "nửa", "rưỡi" -> total = total.add(unit).add(new BigDecimal("0.5"));
                    default -> {
                        return UNREADABLE;
                    }
                }
                digit = -1;
            }
            return total.add(BigDecimal.valueOf(Math.max(digit, 0))).toPlainString();
        }

        private static Set<String> phrases(Matcher amount) {
            String unit = SAME_UNIT.getOrDefault(amount.group(4), amount.group(4));
            if (UNREADABLE.equals(amount.group(1)) || UNREADABLE.equals(amount.group(3))) {
                return Set.of(UNREADABLE);
            }
            BigDecimal half = amount.group(5) == null ? BigDecimal.ZERO : new BigDecimal("0.5");
            BigDecimal first = number(amount.group(1));
            if (amount.group(3) == null) {
                return Set.of(phrase(first.add(half), unit));
            }
            BigDecimal second = number(amount.group(3));
            if ("/".equals(amount.group(2)) && second.signum() != 0) {
                return Set.of(phrase(first.divide(second, 4, RoundingMode.HALF_UP), unit));
            }
            return new HashSet<>(List.of(phrase(first, unit), phrase(second.add(half), unit)));
        }

        private static BigDecimal number(String raw) {
            return new BigDecimal(raw.replace(',', '.'));
        }

        private static String phrase(BigDecimal amount, String unit) {
            return amount.stripTrailingZeros().toPlainString() + " " + unit;
        }
    }
}
