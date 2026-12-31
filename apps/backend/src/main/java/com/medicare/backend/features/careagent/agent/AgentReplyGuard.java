package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter;
import com.medicare.backend.features.careagent.agent.tool.AgentText;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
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
import org.springframework.stereotype.Component;

/**
 * Last check of the agent's own words. An amount is only kept when a tool returned it for the
 * medicine it is said about, and "saved" or "booked" only when the user really confirmed it.
 */
@Component
public class AgentReplyGuard {

    static final String PREPARED_ONLY = "Mình đã soạn sẵn, bạn xem rồi bấm xác nhận thì app mới lưu.";
    static final String NOTHING_SAVED = "Mình chưa lưu hay đặt gì cho bạn.";
    static final String NOT_DONE = "Việc này mình chưa lưu hay đặt cho bạn.";

    /** {@code needsDoctor}: something medical was taken out, so the user should ask a professional. */
    public record Result(String reply, List<String> followUpQuestions, boolean needsDoctor) {}

    private static final String UNIT =
            "(mg|mcg|g|ml|vien|goi|giot|nhat|ong|mieng|lo|tuyp|chai|lan xit)";
    private static final String NUMBER = "(\\d+(?:[.,]\\d+)?)";
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\d.,/])" + NUMBER + "(?:\\s*(/|-|–|den)\\s*" + NUMBER + ")?\\s*" + UNIT + "\\b");
    /** Matched with accents: without them "nằm viện" (in hospital) reads as "five tablets". */
    private static final Pattern NUMBER_WORD = Pattern.compile(
            "(?<!\\p{L})(nửa|một|hai|ba|bốn|năm|sáu|bảy|tám|chín|mười)"
                    + "(?=\\s+(?:viên|gói|giọt|nhát|ống|miếng|lọ|tuýp|chai|ml|mg)(?!\\p{L}))");
    private static final Map<String, String> NUMBER_WORDS = Map.ofEntries(
            Map.entry("nửa", "0,5"), Map.entry("một", "1"), Map.entry("hai", "2"), Map.entry("ba", "3"),
            Map.entry("bốn", "4"), Map.entry("năm", "5"), Map.entry("sáu", "6"), Map.entry("bảy", "7"),
            Map.entry("tám", "8"), Map.entry("chín", "9"), Map.entry("mười", "10"));

    private static final String DONE = "\\bda (?:(?:duoc|giup|ban|cho|anh|chi|vua|soan va) ){0,3}";
    private static final Pattern SAVED = Pattern.compile(
            DONE + "(?:luu(?! y\\b)|them|cap nhat|tao lich|len lich)\\b");
    private static final Pattern BOOKED = Pattern.compile(
            DONE + "(?:dat (?:lich|kham|hen|cho|phieu)|gui (?:yeu cau|phieu|lich))\\b");
    private static final Pattern CANCELLED = Pattern.compile(DONE + "(?:huy|xoa)\\b");
    private static final Pattern CONDITION = Pattern.compile("\\b(?:neu|khi)\\b[^,;:]*$");

    public Result guard(
            String reply,
            List<String> followUps,
            List<MedicineDose> known,
            boolean draftPrepared,
            Set<ActionDraftType> confirmed) {
        Doses doses = new Doses(known);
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
                    && medicalReplacement(question, new Doses(known)).isEmpty()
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
        return claims(SAVED, text) && !confirmed.contains(ActionDraftType.MEDICATION_BATCH)
                || claims(BOOKED, text) && !confirmed.contains(ActionDraftType.FOLLOW_UP_BOOKING)
                || claims(CANCELLED, text) && confirmed.isEmpty();
    }

    /** "Khi bạn đã lưu…" describes a condition, not something that happened. */
    private static boolean claims(Pattern claim, String text) {
        Matcher matcher = claim.matcher(text);
        while (matcher.find()) {
            if (!CONDITION.matcher(text.substring(0, matcher.start())).find()) {
                return true;
            }
        }
        return false;
    }

    private record Name(Pattern pattern, String key) {}

    private record Mention(int start, int end, String key) {}

    /** Amounts by medicine. Remembers the last medicine named, for lists that name it once. */
    private static final class Doses {

        private final Map<String, Set<String>> amounts = new HashMap<>();
        private final List<Name> names = new ArrayList<>();
        private String lastNamed;

        private Doses(List<MedicineDose> known) {
            for (MedicineDose dose : known) {
                String name = fold(dose.medicineName()).trim();
                if (name.isEmpty()) {
                    continue;
                }
                if (!amounts.containsKey(name)) {
                    names.add(new Name(pattern(name), name));
                }
                Set<String> phrases = amounts.computeIfAbsent(name, key -> new HashSet<>());
                if (dose.doseText() != null) {
                    Matcher amount = AMOUNT.matcher(fold(dose.doseText()));
                    while (amount.find()) {
                        phrases.addAll(phrases(amount));
                    }
                }
            }
            names.sort(Comparator.comparingInt((Name name) -> name.key().length()).reversed());
        }

        private boolean allKnown(String sentence) {
            String text = fold(sentence);
            List<Mention> mentions = mentions(text);
            boolean known = true;
            Matcher amount = AMOUNT.matcher(text);
            while (amount.find()) {
                int at = amount.start();
                if (mentions.stream().anyMatch(mention -> mention.start() <= at && at < mention.end())) {
                    continue; // the strength in the name itself
                }
                String medicine = medicineFor(text, amount, mentions);
                known &= medicine != null && amounts.get(medicine).containsAll(phrases(amount));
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
            return lastNamed != null ? lastNamed : names.size() == 1 ? names.get(0).key() : null;
        }

        private List<Mention> mentions(String text) {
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
            mentions.sort(Comparator.comparingInt(Mention::start));
            return mentions;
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

        private static String fold(String text) {
            String marked = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
            return AgentText.fold(NUMBER_WORD.matcher(marked)
                    .replaceAll(word -> NUMBER_WORDS.get(word.group(1))));
        }

        private static Set<String> phrases(Matcher amount) {
            String unit = amount.group(4);
            BigDecimal first = number(amount.group(1));
            if (amount.group(3) == null) {
                return Set.of(phrase(first, unit));
            }
            BigDecimal second = number(amount.group(3));
            if ("/".equals(amount.group(2)) && second.signum() != 0) {
                return Set.of(phrase(first.divide(second, 4, RoundingMode.HALF_UP), unit));
            }
            return new HashSet<>(List.of(phrase(first, unit), phrase(second, unit)));
        }

        private static BigDecimal number(String raw) {
            return new BigDecimal(raw.replace(',', '.'));
        }

        private static String phrase(BigDecimal amount, String unit) {
            return amount.stripTrailingZeros().toPlainString() + " " + unit;
        }
    }
}
