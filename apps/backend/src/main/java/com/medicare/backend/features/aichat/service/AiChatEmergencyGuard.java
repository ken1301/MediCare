package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server-side safety layer for AI chat. It does not rely on the model: a
 * question with emergency warning signs always comes back flagged as an
 * emergency with the "go to emergency" and "book a doctor" actions, even when
 * the model answered calmly or did not answer at all.
 *
 * Keyword matching is a backstop, not a diagnosis. It errs on the side of
 * warning; a simple negation ("không khó thở") is respected.
 */
@Component
public class AiChatEmergencyGuard {

    public static final String EMERGENCY_REPLY =
            "Các dấu hiệu bạn mô tả có thể nguy hiểm. Hãy gọi 115 hoặc đến cơ sở y tế gần nhất ngay, "
                    + "không chờ trả lời trong ứng dụng. Nếu có thể, nhờ người ở bên cạnh hỗ trợ.";
    public static final String EMERGENCY_DISCLAIMER =
            "Cảnh báo tự động từ MediCare. AI không chẩn đoán và không thay thế cấp cứu hay bác sĩ.";

    private static final int MAX_ACTIONS = 8;

    /** Folded (no diacritics, lowercase) warning signs. */
    private static final List<String> SIGNS = List.of(
            "kho tho", "tho gap", "tho rit", "khong tho duoc", "ngung tho", "ngat tho",
            "tim tai", "moi tim", "tai xanh",
            "dau nguc", "tuc nguc", "nhoi nguc",
            "co giat", "dong kinh",
            "ngat xiu", "bat tinh", "hon me", "lu lan", "li bi", "kho danh thuc",
            "chay mau nhieu", "chay mau khong cam", "mat mau nhieu",
            "non ra mau", "ho ra mau", "di ngoai ra mau", "di cau ra mau", "phan den",
            "dot quy", "meo mieng", "yeu nua nguoi", "liet nua nguoi", "noi ngong", "noi kho dot ngot",
            "co cung", "thop phong",
            "ngo doc", "uong nham", "qua lieu",
            "tu sat", "muon chet", "tu lam hai", "khong muon song",
            "sung mat", "sung moi", "sung luoi", "phu hong", "soc phan ve",
            "bong nang", "dien giat", "duoi nuoc", "chan thuong dau",
            "dau dau du doi", "dau bung du doi",
            "bo bu", "khong di tieu");

    private static final Pattern HIGH_FEVER = Pattern.compile(
            "sot\\s*(?:cao\\s*)?(?:tren\\s*|hon\\s*)?(4[0-2])(?:[.,]\\d)?\\s*(?:do|°)?");
    private static final Pattern NEWBORN_FEVER = Pattern.compile(
            "(?:so sinh|duoi\\s*3\\s*thang|[12]\\s*thang tuoi)[^.!?]{0,40}sot|sot[^.!?]{0,40}(?:so sinh|duoi\\s*3\\s*thang)");
    private static final Pattern NEGATION_BEFORE = Pattern.compile("(?:khong|het|chua|khong con|khong bi)\\s*$");

    public boolean isEmergency(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        // "tự tử" and "từ từ" fold to the same letters, so check it with marks.
        String marked = Normalizer.normalize(message, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if (marked.contains("tự tử") || marked.contains("tự vẫn")) {
            return true;
        }
        String text = fold(message);
        for (String sign : SIGNS) {
            int from = 0;
            int index;
            while ((index = text.indexOf(sign, from)) >= 0) {
                if (wholeWords(text, index, sign.length())
                        && (sign.startsWith("khong ") || !negated(text, index))) {
                    return true;
                }
                from = index + sign.length();
            }
        }
        Matcher fever = HIGH_FEVER.matcher(text);
        while (fever.find()) {
            if (!negated(text, fever.start())) {
                return true;
            }
        }
        return NEWBORN_FEVER.matcher(text).find();
    }

    /**
     * Applies the server rules on top of a validated model answer: emergency
     * signs force the emergency flag, and any answer that needs a doctor offers
     * booking.
     */
    public ValidatedChatV2Output enforce(String message, ValidatedChatV2Output output) {
        ChatV2StructuredResponse structured = output.structured();
        boolean emergency = isEmergency(message) || structured.safety().needsEmergency();
        boolean needsDoctor = emergency || structured.safety().needsDoctor();

        Set<String> actions = new LinkedHashSet<>();
        if (emergency) {
            actions.add("go_emergency");
        }
        if (needsDoctor) {
            actions.add("book_doctor");
        }
        actions.addAll(structured.recommendedActions());
        List<String> boundedActions = new ArrayList<>(actions).subList(0, Math.min(actions.size(), MAX_ACTIONS));

        if (!emergency && boundedActions.equals(structured.recommendedActions())
                && needsDoctor == structured.safety().needsDoctor()) {
            return output;
        }
        ChatV2StructuredResponse enforced = new ChatV2StructuredResponse(
                structured.schemaVersion(),
                structured.intent(),
                structured.summary(),
                structured.advice(),
                emergency ? "emergency" : structured.riskLevel(),
                structured.followUpQuestions(),
                List.copyOf(boundedActions),
                new ChatV2SafetyResponse(needsDoctor, emergency, structured.safety().disclaimer()),
                structured.sourceRefs());
        return new ValidatedChatV2Output(output.reply(), enforced, output.sources());
    }

    /** The answer when the AI service fails on a question with emergency signs. */
    public ValidatedChatV2Output fallback() {
        ChatV2StructuredResponse structured = new ChatV2StructuredResponse(
                "chat.v2",
                "symptom_triage",
                "Có dấu hiệu cần được cấp cứu.",
                List.of("Gọi 115 hoặc đến cơ sở y tế gần nhất ngay."),
                "emergency",
                List.of(),
                List.of("go_emergency", "book_doctor"),
                new ChatV2SafetyResponse(true, true, EMERGENCY_DISCLAIMER),
                List.of());
        return new ValidatedChatV2Output(EMERGENCY_REPLY, structured, List.of());
    }

    static String fold(String value) {
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean wholeWords(String text, int index, int length) {
        int end = index + length;
        return (index == 0 || !Character.isLetter(text.charAt(index - 1)))
                && (end >= text.length() || !Character.isLetter(text.charAt(end)));
    }

    private boolean negated(String text, int index) {
        int start = Math.max(0, index - 12);
        return NEGATION_BEFORE.matcher(text.substring(start, index)).find();
    }
}
