package com.medicare.backend.features.ocr.service.impl;

import com.medicare.backend.features.careagent.agent.tool.AgentText;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How often a prescription says to take a medicine: "2 lần/ngày", "mỗi 8 giờ", "khi sốt".
 * Anything unclear or contradictory is left out, because a wrong count sets wrong reminders.
 */
record VietnameseFrequency(Integer timesPerDay, boolean asNeeded) {

    private static final int MOST_TIMES = 6;
    private static final String NUMBER = "(\\d{1,2}|mot|hai|ba|bon)";
    private static final String VERB = "(?:(?:uong|dung|ngam|nho|xit|boi) )?";
    private static final Map<String, Integer> WORDS = Map.of("mot", 1, "hai", 2, "ba", 3, "bon", 4);

    private static final Pattern AS_NEEDED = Pattern.compile(
            "\\bkhi (?:can|sot|dau|ho|kho tho|non|buon non|tieu chay|di ngoai)\\b");
    /** "Dừng" and "dùng" fold to the same word, so only the clear ones are listed. */
    private static final Pattern NEGATED = Pattern.compile("\\b(?:ngung|tranh|khong (?:uong|dung))\\b");
    private static final Pattern RANGE = Pattern.compile(
            "\\b" + NUMBER + " ?(?:-|–|—|den|toi|hoac) ?" + NUMBER + " ?(?:lan|gio|tieng|h)\\b");
    /** "2 ngày 1 lần", "cách ngày 1 lần". */
    private static final Pattern NOT_EVERY_DAY = Pattern.compile(
            "\\b(?:cach|" + NUMBER + ") ngay " + VERB + NUMBER + " lan\\b");
    private static final Pattern DAY_THEN_TIMES = Pattern.compile("\\bngay " + VERB + NUMBER + " lan\\b");
    private static final Pattern TIMES_THEN_DAY = Pattern.compile(
            "\\b" + NUMBER + " lan ?(?:/|moi|mot|trong)? ?(?:1 )?ngay\\b");
    private static final Pattern EVERY_HOURS = Pattern.compile("\\b(?:cach|moi)(?: nhau)? (\\d{1,2}) ?(?:gio|tieng|h)\\b");
    private static final Pattern PART_OF_DAY = Pattern.compile("\\b(sang|trua|chieu|toi)\\b(?! da\\b| thieu\\b)");
    /** Nothing but parts of the day: "mỗi sáng", "sáng, tối sau khi ăn". */
    private static final Pattern ONLY_PARTS_OF_DAY = Pattern.compile(
            "(?:(?:moi|hang|ngay|buoi|vao|luc|va|uong|dung|sang|trua|chieu|toi|truoc|sau|khi|an|di|ngu)\\b[\\s,;:()-]*)+");

    /** "sáng 5ml", "tối: uống 1/2 viên". */
    private static final Pattern PART_WITH_DOSE = Pattern.compile(
            "\\b(sang|trua|chieu|toi) ?:? ?" + VERB
                    + "(\\d+(?:[.,/]\\d+)?|½) ?(vien nang|vien|goi|ml|mg|giot|ong|nhat|mieng|thia|muong)\\b");

    /** "Uống 1 viên trước ăn sáng": a dose said once, ahead of the part of the day. */
    private static final Pattern DOSE_FIRST = Pattern.compile(
            "^" + VERB + "(?:\\d+(?:[.,/]\\d+)?|½) ?(?:vien nang|vien|goi|ml|mg|giot|ong|nhat|mieng|thia|muong)\\b[\\s,]*");

    static Optional<VietnameseFrequency> read(String text) {
        String folded = AgentText.fold(text).trim();
        if (NEGATED.matcher(folded).find()) {
            return Optional.empty();
        }
        if (AS_NEEDED.matcher(folded).find()) {
            return Optional.of(new VietnameseFrequency(null, true));
        }
        if (RANGE.matcher(folded).find() || NOT_EVERY_DAY.matcher(folded).find()) {
            return Optional.empty();
        }

        Set<String> doses = new HashSet<>();
        Set<String> dosedParts = new HashSet<>();
        Matcher dosed = PART_WITH_DOSE.matcher(folded);
        while (dosed.find()) {
            doses.add(dosed.group(2) + dosed.group(3));
            if (!dosedParts.add(dosed.group(1))) {
                return Optional.empty();
            }
        }
        // The reminder holds one dose, so "sáng 1 viên, tối 2 viên" needs a person.
        if (doses.size() > 1) {
            return Optional.empty();
        }
        folded = PART_WITH_DOSE.matcher(folded).replaceAll("$1");

        Set<Integer> counts = new HashSet<>();
        for (Pattern pattern : Set.of(DAY_THEN_TIMES, TIMES_THEN_DAY)) {
            Matcher matcher = pattern.matcher(folded);
            while (matcher.find()) {
                String number = matcher.group(1);
                counts.add(WORDS.containsKey(number) ? WORDS.get(number) : Integer.valueOf(number));
            }
        }
        Matcher hours = EVERY_HOURS.matcher(folded);
        while (hours.find()) {
            int gap = Integer.parseInt(hours.group(1));
            counts.add(gap > 0 && 24 % gap == 0 ? 24 / gap : 0);
        }
        Set<String> parts = new HashSet<>();
        Matcher part = PART_OF_DAY.matcher(folded);
        while (part.find()) {
            parts.add(part.group(1));
        }
        if (!dosedParts.isEmpty() && !dosedParts.equals(parts)) {
            return Optional.empty();
        }
        String rest = DOSE_FIRST.matcher(folded).replaceFirst("");
        if (!parts.isEmpty() && (!counts.isEmpty() || ONLY_PARTS_OF_DAY.matcher(rest).matches())) {
            counts.add(parts.size());
        }

        if (counts.size() != 1) {
            return Optional.empty();
        }
        int times = counts.iterator().next();
        return times >= 1 && times <= MOST_TIMES
                ? Optional.of(new VietnameseFrequency(times, false))
                : Optional.empty();
    }
}
