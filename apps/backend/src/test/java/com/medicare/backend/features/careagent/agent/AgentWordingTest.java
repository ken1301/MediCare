package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AgentWordingTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "bạn đã khai dị ứng (DECLARED) nhưng còn ghi chú (hasUncheckedAllergyNote=true)."
                    + "|bạn đã khai dị ứng nhưng còn ghi chú.",
            "hiện có cảnh báo DUPLICATE_ACTIVE.|hiện có cảnh báo trùng với thuốc đang dùng.",
            "Tư vấn qua chat (ONLINE_CHAT)|Tư vấn qua chat",
            "Chọn ONLINE_CHAT hay OFFLINE_CLINIC?|Chọn tư vấn qua chat hay khám tại phòng khám?",
            "ca MORNING gần nhất|ca sáng gần nhất",
            "Uống Paracetamol (PO) 1 viên (sau ăn) ngày 02/01.|Uống Paracetamol (PO) 1 viên (sau ăn) ngày 02/01.",
            "Mã 2027-13-45 giữ nguyên.|Mã 2027-13-45 giữ nguyên."})
    void plain(String raw, String shown) {
        assertThat(AgentWording.plain(raw)).isEqualTo(shown);
    }
}
