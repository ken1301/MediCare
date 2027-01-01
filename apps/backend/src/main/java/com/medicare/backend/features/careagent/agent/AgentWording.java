package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.careagent.agent.tool.AgentDates;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns the codes and dates of the tools into words, for when the model repeats them as they are. */
final class AgentWording {

    private static final Pattern ISO_DATE =
            Pattern.compile("(?<![\\d-])(20\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])(?![\\d-])");
    private static final Pattern FIELD_IN_BRACKETS =
            Pattern.compile("\\s*\\([a-z]+(?:[A-Z][a-z]+)+\\s*[=:]\\s*\\w+\\)");
    private static final Pattern CODE_IN_BRACKETS = Pattern.compile("\\s*\\((?:OFFLINE_CLINIC|ONLINE_CHAT"
            + "|NOT_DECLARED|DECLARED|DUPLICATE_ACTIVE|DUPLICATE_IN_PRESCRIPTION|ALLERGY_MATCH|UNKNOWN_MEDICINE)\\)");
    private static final Pattern SHIFT = Pattern.compile("(?iu)(buổi|ca)\\s+(?-i:(MORNING|AFTERNOON))\\b");
    private static final String WEEKDAY = "(?:thứ (?:hai|ba|tư|năm|sáu|bảy)|chủ nhật)";
    /** "hôm nay (Thứ Sáu, 02/01/2027)"; without a year two digits are needed, so "1/2 viên" is no date. */
    private static final Pattern TODAY = Pattern.compile("(?iu)(?<!\\p{L})hôm nay(?:[ ,(]|là|ngày|" + WEEKDAY + "){1,12}"
            + "(?<!\\d)(?:\\d{1,2}/\\d{1,2}/\\d{4}|\\d{2}/\\d{2})(?![\\d/])(?: \\(" + WEEKDAY + "\\))?");
    private static final Pattern DAY = Pattern.compile("(\\d{1,2})/(\\d{1,2})(/\\d{4})?");
    private static final Pattern WEEKDAY_NAME = Pattern.compile("(?iu)" + WEEKDAY);
    private static final Map<Pattern, String> CODES = new LinkedHashMap<>();

    static {
        Map.of("MORNING", "buổi sáng", "AFTERNOON", "buổi chiều",
                "OFFLINE_CLINIC", "khám tại phòng khám", "ONLINE_CHAT", "tư vấn qua chat",
                "DUPLICATE_ACTIVE", "trùng với thuốc đang dùng",
                "DUPLICATE_IN_PRESCRIPTION", "trùng thuốc trong đơn",
                "ALLERGY_MATCH", "trùng với dị ứng đã khai",
                "UNKNOWN_MEDICINE", "thuốc chưa đối chiếu được",
                "NOT_DECLARED", "chưa khai")
                .forEach((code, words) -> CODES.put(Pattern.compile("\\b" + code + "\\b"), words));
    }

    private AgentWording() {
    }

    /** The server knows which day it is; a date or weekday the model got wrong for "hôm nay" is put right. */
    static String withToday(String text, LocalDate today) {
        return TODAY.matcher(text).replaceAll(said -> {
            String dated = DAY.matcher(said.group()).replaceAll(day -> {
                boolean right = Integer.parseInt(day.group(1)) == today.getDayOfMonth()
                        && Integer.parseInt(day.group(2)) == today.getMonthValue()
                        && (day.group(3) == null || day.group(3).equals("/" + today.getYear()));
                return right ? day.group() : "%02d/%02d%s".formatted(today.getDayOfMonth(), today.getMonthValue(),
                        day.group(3) == null ? "" : "/" + today.getYear());
            });
            String weekday = AgentDates.weekday(today);
            return Matcher.quoteReplacement(WEEKDAY_NAME.matcher(dated).replaceAll(
                    name -> name.group().equalsIgnoreCase(weekday) ? name.group() : weekday));
        });
    }

    static String plain(String text) {
        if (text == null) {
            return null;
        }
        String result = ISO_DATE.matcher(text).replaceAll("$3/$2/$1");
        result = FIELD_IN_BRACKETS.matcher(result).replaceAll("");
        result = CODE_IN_BRACKETS.matcher(result).replaceAll("");
        result = SHIFT.matcher(result).replaceAll(match ->
                match.group(1) + ("MORNING".equals(match.group(2)) ? " sáng" : " chiều"));
        for (Map.Entry<Pattern, String> code : CODES.entrySet()) {
            result = code.getKey().matcher(result).replaceAll(code.getValue());
        }
        return result;
    }
}
