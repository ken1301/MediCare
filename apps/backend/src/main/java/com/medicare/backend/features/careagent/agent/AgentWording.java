package com.medicare.backend.features.careagent.agent;

import java.util.LinkedHashMap;
import java.util.Map;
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
