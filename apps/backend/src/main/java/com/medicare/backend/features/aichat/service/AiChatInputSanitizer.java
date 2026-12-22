package com.medicare.backend.features.aichat.service;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hides personal numbers in a chat question before it is stored or sent to the AI service.
 * Measurements such as temperature, weight, dates or blood pressure are left alone.
 */
@Component
public class AiChatInputSanitizer {

    private record Rule(Pattern pattern, String replacement) {
    }

    // Order matters: e-mail and insurance codes first, then phones, then bare ID numbers.
    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email]"),
            new Rule(Pattern.compile("(?<![A-Za-z0-9])[A-Za-z]{2}\\d{13}(?!\\d)"), "[mã BHYT]"),
            new Rule(Pattern.compile("(?<![\\d+])(?:\\+84|0)(?:[ .]?\\d){9,10}(?!\\d)"), "[số điện thoại]"),
            new Rule(Pattern.compile("(?<!\\d)(?:\\d{12}|\\d{9})(?!\\d)"), "[số giấy tờ]"));

    public record Result(String text, boolean redacted) {
    }

    public Result sanitize(String message) {
        if (message == null || message.isEmpty()) {
            return new Result(message, false);
        }
        String text = message;
        boolean redacted = false;
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            if (matcher.find()) {
                redacted = true;
                text = matcher.replaceAll(Matcher.quoteReplacement(rule.replacement()));
            }
        }
        return new Result(text, redacted);
    }
}
