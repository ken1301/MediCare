package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatEmergencyGuardTest {

    private final AiChatEmergencyGuard guard = new AiChatEmergencyGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "Bé đang co giật, gọi không tỉnh",
            "be dang co giat",
            "Mẹ tôi đau ngực dữ dội và vã mồ hôi",
            "Tôi KHÓ THỞ quá",
            "Con sốt 40 độ từ tối qua",
            "sốt cao trên 40,5",
            "Trẻ sơ sinh 20 ngày tuổi bị sốt",
            "Bé uống nhầm thuốc của bà",
            "Tôi muốn tự tử",
            "Méo miệng, yếu nửa người đột ngột",
            "Môi sưng, phù họng sau khi ăn tôm",
            "Bé bỏ bú và lừ đừ, lả đi",
            "Bé lừ đừ, li bì",
            "Mẹ tôi đau thắt ngực, vã mồ hôi lạnh",
            "Cháu thở rất nhanh, rút lõm lồng ngực"
    })
    void flagsEmergencySignsWithOrWithoutMarks(String message) {
        assertTrue(guard.isEmergency(message), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bé không khó thở, chỉ ho nhẹ",
            "Đã hết khó thở rồi",
            "Uống thuốc từ từ có sao không?",
            "Bé ăn khó thôi, có cần bổ sung vitamin?",
            "Sốt 38 độ thì nên làm gì?",
            "Lịch tiêm phòng tháng sau của bé là gì?",
            ""
    })
    void doesNotFlagOrdinaryQuestions(String message) {
        assertFalse(guard.isEmergency(message), message);
    }

    @Test
    void addsBookingWhenTheModelSaysToSeeADoctor() {
        ValidatedChatV2Output output = output("medium", List.of(), new ChatV2SafetyResponse(true, false, "x"));

        ValidatedChatV2Output enforced = guard.enforce("Ho 3 tuần chưa khỏi", output);

        assertEquals(List.of("book_doctor"), enforced.structured().recommendedActions());
        assertEquals("medium", enforced.structured().riskLevel());
        assertFalse(enforced.structured().safety().needsEmergency());
    }

    @Test
    void leavesAnOrdinaryAnswerUntouched() {
        ValidatedChatV2Output output = output("low", List.of("track_symptom"),
                new ChatV2SafetyResponse(false, false, "x"));

        assertSame(output, guard.enforce("Nên uống bao nhiêu nước mỗi ngày?", output));
    }

    @Test
    void fallbackIsAConsistentEmergencyAnswer() {
        ValidatedChatV2Output fallback = guard.fallback();

        assertEquals("emergency", fallback.structured().riskLevel());
        assertTrue(fallback.structured().safety().needsEmergency());
        assertTrue(fallback.structured().safety().needsDoctor());
        assertEquals(List.of("go_emergency", "book_doctor"), fallback.structured().recommendedActions());
        assertTrue(fallback.reply().contains("115"));
    }

    private ValidatedChatV2Output output(String risk, List<String> actions, ChatV2SafetyResponse safety) {
        return new ValidatedChatV2Output("Trả lời.",
                new ChatV2StructuredResponse("chat.v2", "general_health", "Tóm tắt.", List.of(), risk,
                        List.of(), actions, safety, List.of()),
                List.of());
    }
}
