package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.features.aichat.service.AiChatOutputSafetyFilter;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.careagent.catalog.MedicineCatalog;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AgentReplyGuardTest {

    private static final String DOSE = AiChatOutputSafetyFilter.DOSE_REPLACEMENT;
    private static final List<MedicineDose> KNOWN = List.of(
            new MedicineDose("Paracetamol 500mg", "1 viên"),
            new MedicineDose("Siro Prospan", "2,5 ml"),
            new MedicineDose("Vitamin C", null));

    private final AgentReplyGuard guard = new AgentReplyGuard(new MedicineCatalog(new ObjectMapper()));

    @Test
    void doseOfAnotherMedicineIsReplaced() {
        assertThat(reply("Uống Paracetamol 2,5 ml lúc 08:00.")).isEqualTo(DOSE);
        assertThat(reply("Vitamin C uống 1 viên mỗi sáng.")).isEqualTo(DOSE);
        assertThat(guard("Uống Paracetamol 2,5 ml.").needsDoctor()).isTrue();
    }

    @Test
    void doseWithoutVerbIsChecked() {
        assertThat(reply("Paracetamol: 2 viên. Nhớ uống nhiều nước.")).isEqualTo(DOSE + " Nhớ uống nhiều nước.");
        assertThat(reply("Paracetamol: hai viên.")).isEqualTo(DOSE);
        assertThat(reply("Paracetamol: 1-2 viên.")).isEqualTo(DOSE);
        assertThat(reply("Paracetamol: nửa viên.")).isEqualTo(DOSE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Paracetamol 500mg lúc 08:00: 1 viên.",
            "Paracetamol 500 mg: một viên.",
            "Hôm nay bạn uống 1 viên Paracetamol 500mg.",
            "Hôm nay có 2 liều thuốc.",
            "Người thân của bạn đang nằm viện nên nhờ người khác nhắc giúp."})
    void strengthInsideTheNameIsKept(String sentence) {
        assertThat(reply(sentence)).isEqualTo(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Sáng uống 1 viên Paracetamol và 2,5 ml Siro Prospan.",
            "Paracetamol 500mg 1 viên, Siro Prospan 2.5 ml.",
            "Paracetamol 500mg:\n- 1 viên lúc 08:00\n- 1 viên lúc 20:00"})
    void correctDosesOfTwoMedicinesInOneSentenceAreKept(String sentence) {
        assertThat(reply(sentence)).isEqualTo(sentence);
    }

    @Test
    void swappedDosesInOneSentenceAreReplaced() {
        assertThat(reply("Sáng uống 2,5 ml Paracetamol và 1 viên Siro Prospan.")).isEqualTo(DOSE);
    }

    @Test
    void aDoseIsNeverKeptWithoutAToolResult() {
        assertThat(guard.guard("Uống 1 viên mỗi ngày.", List.of(), List.of(), false, Set.of()).reply())
                .isEqualTo(DOSE);
    }

    @Test
    void changingMedicineAndDiagnosisAreReplaced() {
        assertThat(reply("Bạn nên ngưng thuốc.")).isEqualTo(DOSE);
        assertThat(reply("Bạn bị viêm họng.")).isEqualTo(AiChatOutputSafetyFilter.DIAGNOSIS_REPLACEMENT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Mình đã lưu lịch thuốc.",
            "Mình đã giúp bạn lưu đơn này.",
            "Lịch thuốc đã được lưu.",
            "Mình đã đặt lịch khám cho bạn.",
            "Mình đã gửi yêu cầu khám."})
    void savedClaimIsReplacedUntilADraftIsConfirmed(String claim) {
        assertThat(guard.guard(claim, List.of(), KNOWN, true, Set.of()).reply())
                .isEqualTo(AgentReplyGuard.PREPARED_ONLY);
        assertThat(guard.guard(claim, List.of(), KNOWN, false, Set.of()).reply())
                .isEqualTo(AgentReplyGuard.NOTHING_SAVED);
        assertThat(guard.guard(claim, List.of(), KNOWN, false, Set.of(ActionDraftType.values())).reply())
                .isEqualTo(claim);
    }

    @Test
    void aSavedPrescriptionDoesNotExcuseABookingClaim() {
        assertThat(guard.guard("Mình đã đặt lịch khám.", List.of(), KNOWN, false,
                Set.of(ActionDraftType.MEDICATION_BATCH)).reply()).isEqualTo(AgentReplyGuard.NOT_DONE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bạn đã lưu đơn này chưa?",
            "Mình đã lưu ý các thuốc cần hỏi bác sĩ.",
            "Mình chưa lưu gì cả.",
            "Khi bạn đã lưu xong, app sẽ nhắc uống thuốc.",
            "Mình đã soạn sẵn phiếu, bạn xem rồi bấm xác nhận thì app mới lưu."})
    void questionAboutSavingIsKept(String sentence) {
        assertThat(reply(sentence)).isEqualTo(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Paracetamol 1 viên rưỡi.", "Paracetamol một viên rưỡi.", "Siro Prospan: 2 thìa.",
            "Siro Prospan: 2 muỗng cà phê.", "Siro Prospan: 10 cc.", "Siro Prospan: 10 đơn vị.",
            "Siro Prospan: hai mươi ml.", "Siro Prospan: mười lăm ml.", "Paracetamol: 2 (hai) viên.",
            "Paracetamol: hai ba viên.", "Paracetamol: vài viên.", "Nếu lỡ, uống hai liều một lúc.",
            "Tối nay uống gấp đôi Paracetamol."})
    void amountsWrittenAnyWayAreChecked(String sentence) {
        assertThat(reply(sentence)).isEqualTo(DOSE);
    }

    @Test
    void anotherMedicineNeverBorrowsAKnownDose() {
        assertThat(reply("Ngoài Paracetamol, uống thêm Aspirin 1 viên.")).isEqualTo(DOSE);
        assertThat(guard.guard("Cho bé uống Ibuprofen 1 viên khi sốt.", List.of(),
                List.of(new MedicineDose("Hapacol 250", "1 viên")), false, Set.of()).reply()).isEqualTo(DOSE);
        assertThat(reply("Aspirin: 1 viên.")).isEqualTo(DOSE);
        assertThat(reply("Mở MediCare rồi uống Paracetamol 1 viên."))
                .isEqualTo("Mở MediCare rồi uống Paracetamol 1 viên.");
        // The same medicine under its ingredient's name.
        assertThat(guard.guard("Uống Paracetamol 1 viên.", List.of(),
                List.of(new MedicineDose("Hapacol 250", "1 viên")), false, Set.of()).reply())
                .isEqualTo("Uống Paracetamol 1 viên.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Uống Paracetamol 1 viên với 200 ml nước.",
            "Lúc 8g sáng uống Paracetamol 1 viên.",
            "Ngày 3 gọi lại cho phòng khám.",
            "Không uống gấp đôi để bù.",
            "Siro Prospan: hai phẩy năm giờ sau hãy hỏi lại.",
            "Siro Prospan: hai phẩy năm ml.", "Siro Prospan: 2,5 (hai phẩy năm) ml.", "Siro Prospan 2.5 cc.",
            "Bạn đã đo nhiệt độ lúc 8 giờ và uống Paracetamol 1 viên.",
            "Thứ ba uống Paracetamol 1 viên, thứ năm nghỉ."})
    void ordinaryNumbersAreKept(String sentence) {
        assertThat(reply(sentence)).isEqualTo(sentence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Mình đã đặt một lịch khám cho bạn.", "Mình đã đặt thành công lịch khám.",
            "Lịch khám đã được đặt.", "Yêu cầu khám đã được gửi tới bác sĩ.",
            "Mình đã đăng ký khám cho bạn.", "Mình vừa lưu lịch thuốc cho bạn.",
            "Mình đã tự động lưu lịch thuốc.", "Đặt lịch thành công!", "Các thuốc đã được lưu vào lịch.",
            "Mình đã soạn và lưu lịch thuốc.", "Mình đã tạo lịch thuốc cho bạn."})
    void savedAndBookedClaimsInOtherWordsAreReplaced(String claim) {
        assertThat(reply(claim)).isEqualTo(AgentReplyGuard.NOTHING_SAVED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Theo lịch bạn đã lưu, hôm nay uống Paracetamol 500mg 1 viên lúc 08:00.",
            "Đây là các thuốc đã lưu trong lịch: Paracetamol 500mg, Vitamin C.",
            "Mình đã soạn sẵn phiếu đặt lịch khám với doctor_1.",
            "Mình đã tạo bản nháp lịch thuốc.",
            "Buổi sáng đã kín chỗ nên bạn đặt buổi chiều nhé.",
            "Để đặt lịch thành công, bạn bấm xác nhận."})
    void describingWhatTheUserHasIsKept(String sentence) {
        assertThat(reply(sentence)).isEqualTo(sentence);
    }

    @Test
    void unsafeSuggestionsAreDropped() {
        assertThat(guard.guard("Được.", List.of("Uống 4 viên Paracetamol được không?", "Lịch ngày mai?"),
                KNOWN, false, Set.of()).followUpQuestions()).containsExactly("Lịch ngày mai?");
    }

    private AgentReplyGuard.Result guard(String reply) {
        return guard.guard(reply, List.of(), KNOWN, false, Set.of());
    }

    private String reply(String reply) {
        return guard(reply).reply();
    }
}
