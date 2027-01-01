package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.careagent.agent.tool.AgentText;
import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The weekdays a question names as a visit day, typed with or without accents. */
final class AskedWeekday {

    /** "Bác sĩ thứ hai" is the second doctor, "mùa thu năm nay" no Thursday and "T3 500" a medicine. */
    private static final Pattern DAY = Pattern.compile(
            "(?<!\\b(?:bac si|bs|nguoi|lan|mua|vien|lieu|phieu) )\\bthu (hai|ba|tu|nam|sau|bay|[2-7])\\b"
                    + "|\\bt([2-7])\\b(?! ?\\d)|\\b(chu nhat|cn)\\b");
    /** "Sốt từ thứ hai", "từ thứ hai đến thứ tư": a start or a range, not one day. Folded, "thứ tư" also ends in "tu". */
    private static final Pattern SINCE = Pattern.compile(
            "(?<!\\bthu )\\btu (?:(?:hom|sang|trua|chieu|toi|dem) )?NAME(?: (?:den|toi) (?:het )?NAME)?"
                    .replace("NAME", "(?:thu (?:hai|ba|tu|nam|sau|bay|[2-7])|t[2-7]|chu nhat|cn)\\b"));
    private static final Map<String, DayOfWeek> DAYS = Map.ofEntries(
            Map.entry("hai", DayOfWeek.MONDAY), Map.entry("2", DayOfWeek.MONDAY),
            Map.entry("ba", DayOfWeek.TUESDAY), Map.entry("3", DayOfWeek.TUESDAY),
            Map.entry("tu", DayOfWeek.WEDNESDAY), Map.entry("4", DayOfWeek.WEDNESDAY),
            Map.entry("nam", DayOfWeek.THURSDAY), Map.entry("5", DayOfWeek.THURSDAY),
            Map.entry("sau", DayOfWeek.FRIDAY), Map.entry("6", DayOfWeek.FRIDAY),
            Map.entry("bay", DayOfWeek.SATURDAY), Map.entry("7", DayOfWeek.SATURDAY));

    private AskedWeekday() {
    }

    static Set<DayOfWeek> in(String question) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        Matcher matcher = DAY.matcher(SINCE.matcher(AgentText.fold(question)).replaceAll(","));
        while (matcher.find()) {
            String name = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            days.add(name == null ? DayOfWeek.SUNDAY : DAYS.get(name));
        }
        return days;
    }
}
