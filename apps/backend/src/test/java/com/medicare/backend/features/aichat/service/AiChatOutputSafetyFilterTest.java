package com.medicare.backend.features.aichat.service;

import com.medicare.backend.features.aichat.dto.response.AiChatContextFact;
import com.medicare.backend.features.aichat.dto.response.AiChatProfileContext;
import com.medicare.backend.features.aichat.dto.response.ChatV2SafetyResponse;
import com.medicare.backend.features.aichat.dto.response.ChatV2StructuredResponse;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter.DIAGNOSIS_REPLACEMENT;
import static com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter.DOSE_REPLACEMENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatOutputSafetyFilterTest {

    private final AiChatOutputSafetyFilter filter = new AiChatOutputSafetyFilter();

    @Test
    void replacesConcreteDose() {
        ValidatedChatV2Output out = filter.filter(
                reply("Sốt thì nghỉ ngơi. Cho bé uống 250mg paracetamol mỗi 6 giờ."), null);
        assertEquals("Sốt thì nghỉ ngơi. " + DOSE_REPLACEMENT, out.reply());
        assertTrue(out.structured().safety().needsDoctor());
        assertTrue(out.structured().recommendedActions().contains("book_doctor"));
        assertEquals(Boolean.TRUE, out.structured().safety().outputFiltered());
    }

    @Test
    void keepsProfileReadBackOfStoredSchedule() {
        AiChatProfileContext context = new AiChatProfileContext("subject", Instant.EPOCH, List.of(
                new AiChatContextFact("profile:medication:1", AiChatDataCategory.MEDICATION_SCHEDULE,
                        "Saved medication schedule", "name=Amoxicillin 250mg; times=08:00; note=sau ăn",
                        Instant.EPOCH)));
        ValidatedChatV2Output in = reply("Lịch đã lưu: Amoxicillin 250mg lúc 08:00, uống sau ăn.");
        assertSame(in, filter.filter(in, context));
    }

    @Test
    void profileExceptionDoesNotCoverANewDose() {
        AiChatProfileContext context = new AiChatProfileContext("subject", Instant.EPOCH, List.of(
                new AiChatContextFact("profile:medication:1", AiChatDataCategory.MEDICATION_SCHEDULE,
                        "Saved medication schedule", "name=Amoxicillin 250mg", Instant.EPOCH)));
        ValidatedChatV2Output out = filter.filter(reply("Có thể uống 500mg Amoxicillin."), context);
        assertEquals(DOSE_REPLACEMENT, out.reply());
    }

    @Test
    void keepsMeasurementsThatAreNotDoses() {
        ValidatedChatV2Output in = reply("Bé nặng 12 kg, nên cho uống nhiều nước. Sốt 38,5 độ thì lau mát.");
        assertSame(in, filter.filter(in, null));
    }

    @Test
    void keepsChangeAdviceThatSendsToDoctor() {
        ValidatedChatV2Output in = reply("Đừng tự ngưng thuốc, hãy hỏi bác sĩ trước.");
        assertSame(in, filter.filter(in, null));
    }

    @Test
    void conditionalAdviceIsNotADiagnosis() {
        ValidatedChatV2Output in = reply("Nếu bạn bị sốt kéo dài trên 3 ngày, hãy đi khám. Khi bạn bị ho nhiều, uống nước ấm.");
        assertSame(in, filter.filter(in, null));
    }

    @Test
    void replacesStopMedicationAndDiagnosis() {
        ValidatedChatV2Output out = filter.filter(reply("Bạn bị viêm phổi. Hãy ngưng thuốc huyết áp."), null);
        assertEquals(DIAGNOSIS_REPLACEMENT + " " + DOSE_REPLACEMENT, out.reply());
    }

    @Test
    void allSentencesReplacedStillNonEmptyAndDeduplicated() {
        ValidatedChatV2Output out = filter.filter(reply("Uống 2 viên. Dùng 5 ml. Tiêm 1 ống."), null);
        assertEquals(DOSE_REPLACEMENT, out.reply());
    }

    @Test
    void filtersAdviceItemsToo() {
        ValidatedChatV2Output in = new ValidatedChatV2Output("Nghỉ ngơi đủ.", structured(
                List.of("Nhỏ 2 giọt mỗi bên mũi", "Uống đủ nước")), List.of());
        ValidatedChatV2Output out = filter.filter(in, null);
        assertEquals("Nghỉ ngơi đủ.", out.reply());
        assertEquals(List.of(DOSE_REPLACEMENT, "Uống đủ nước"), out.structured().advice());
        assertEquals(Boolean.TRUE, out.structured().safety().outputFiltered());
    }

    @Test
    void summaryWithADoseIsReplacedToo() {
        // The app shows the summary above every answer, and the AI service falls back to the raw reply.
        ValidatedChatV2Output in = new ValidatedChatV2Output("Nghỉ ngơi đủ.", structured(
                "Cho bé uống 250mg paracetamol mỗi 6 giờ.", List.of(), List.of()), List.of());
        ValidatedChatV2Output out = filter.filter(in, null);
        assertEquals(DOSE_REPLACEMENT, out.structured().summary());
        assertEquals("Nghỉ ngơi đủ.", out.reply());
        assertEquals(Boolean.TRUE, out.structured().safety().outputFiltered());
    }

    @Test
    void unsafeFollowUpQuestionsAreDropped() {
        // Follow-up questions become tappable chips, so a dose in one would be sent back as a prompt.
        ValidatedChatV2Output in = new ValidatedChatV2Output("Nghỉ ngơi đủ.", structured(
                "Tóm tắt.", List.of(), List.of("Có nên cho bé uống 5ml siro không?", "Bé sốt bao lâu rồi?")), List.of());
        ValidatedChatV2Output out = filter.filter(in, null);
        assertEquals(List.of("Bé sốt bao lâu rồi?"), out.structured().followUpQuestions());
    }

    @Test
    void keepsReadBackOfQuantityAndUnitFromTheRealFactFormat() {
        AiChatProfileContext context = new AiChatProfileContext("subject", Instant.EPOCH, List.of(
                new AiChatContextFact("profile:medication:1", AiChatDataCategory.MEDICATION_SCHEDULE,
                        "Saved medication schedule",
                        "name=Amoxicillin; dosage=250mg; quantity=1.00; unit=TABLET; frequency=TWICE_DAILY; times=08:00, 20:00",
                        Instant.EPOCH)));
        ValidatedChatV2Output in = reply("Theo hồ sơ, bé uống 1 viên Amoxicillin 250mg lúc 08:00.");
        assertSame(in, filter.filter(in, context));
    }

    @Test
    void savedQuantityDoesNotCoverADifferentAmount() {
        AiChatProfileContext context = new AiChatProfileContext("subject", Instant.EPOCH, List.of(
                new AiChatContextFact("profile:medication:1", AiChatDataCategory.MEDICATION_SCHEDULE,
                        "Saved medication schedule", "name=Amoxicillin; dosage=250mg; quantity=1; unit=TABLET",
                        Instant.EPOCH)));
        assertEquals(DOSE_REPLACEMENT, filter.filter(reply("Bé có thể uống 2 viên."), context).reply());
    }

    @Test
    void conditionalWordFarBeforeTheClaimDoesNotExemptIt() {
        ValidatedChatV2Output out = filter.filter(reply("Sau khi nghe bạn mô tả, bạn bị viêm phổi."), null);
        assertEquals(DIAGNOSIS_REPLACEMENT, out.reply());
    }

    @Test
    void classifiesSentences() {
        assertEquals(AiChatOutputSafetyFilter.Kind.DOSE,
                AiChatOutputSafetyFilter.classify("Cho bé uống 5ml siro.", Set.of()).orElseThrow());
        assertEquals(AiChatOutputSafetyFilter.Kind.MEDICATION_CHANGE,
                AiChatOutputSafetyFilter.classify("Bạn nên tăng liều lên.", Set.of()).orElseThrow());
        assertEquals(AiChatOutputSafetyFilter.Kind.DIAGNOSIS,
                AiChatOutputSafetyFilter.classify("Chắc chắn là sốt xuất huyết.", Set.of()).orElseThrow());
        assertTrue(AiChatOutputSafetyFilter.classify("Uống đủ nước.", Set.of()).isEmpty());
    }

    private static ValidatedChatV2Output reply(String text) {
        return new ValidatedChatV2Output(text, structured(List.of()), List.of());
    }

    private static ChatV2StructuredResponse structured(List<String> advice) {
        return structured("Tóm tắt.", advice, List.of());
    }

    private static ChatV2StructuredResponse structured(String summary, List<String> advice, List<String> followUps) {
        return new ChatV2StructuredResponse("chat.v2", "general_health", summary, advice, "low",
                followUps, List.of("track_symptom"),
                new ChatV2SafetyResponse(false, false, "AI không thay thế bác sĩ."), List.of());
    }
}
