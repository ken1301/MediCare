package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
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

    /** 01/01/2027 is a Friday. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Hôm nay 02/01/2027 (Thứ Sáu), lịch như sau:|Hôm nay 01/01/2027 (Thứ Sáu), lịch như sau:",
            "Hôm nay là Thứ Bảy, ngày 02/01/2027.|Hôm nay là Thứ Sáu, ngày 01/01/2027.",
            "Lịch hôm nay (02/01): Hapacol.|Lịch hôm nay (01/01): Hapacol.",
            "Hôm nay, 2/1/2027, có 1 thuốc.|Hôm nay, 01/01/2027, có 1 thuốc.",
            "Hôm nay thứ sáu 1/1/2027.|Hôm nay thứ sáu 1/1/2027.",
            "Hôm nay uống đủ, ngày mai 02/01/2027 còn 1 liều.|Hôm nay uống đủ, ngày mai 02/01/2027 còn 1 liều.",
            "Từ hôm nay đến 05/01/2027 có 3 thuốc.|Từ hôm nay đến 05/01/2027 có 3 thuốc.",
            "Hôm nay 1/2 viên Hapacol.|Hôm nay 1/2 viên Hapacol.",
            "Khám Thứ Hai 04/01/2027.|Khám Thứ Hai 04/01/2027."})
    void todayIsAlwaysTheRealDay(String raw, String shown) {
        assertThat(AgentWording.withToday(raw, LocalDate.of(2027, 1, 1))).isEqualTo(shown);
    }
}
