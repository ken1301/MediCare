package com.medicare.backend.features.ocr.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class VietnameseFrequencyTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "2 lần/ngày | 2",
            "2 lần mỗi ngày | 2",
            "Ngày 2 lần | 2",
            "Ngày uống 3 lần | 3",
            "ngay uong 3 lan | 3",
            "ngày 4 lần | 4",
            "Ngày một lần | 1",
            "3 lần mỗi ngày: sáng, chiều, tối | 3",
            "2 lần mỗi ngày (sáng và tối) | 2",
            "1 lần mỗi ngày vào buổi sáng | 1",
            "2 lần/ngày trong 2 tuần | 2",
            "3 lần/ngày, tối đa 4 viên | 3",
            "Mỗi 8 giờ | 3",
            "cách 8 giờ một lần | 3",
            "Cách 12 tiếng | 2",
            "Mỗi sáng | 1",
            "Buổi tối | 1",
            "Sáng, trưa, chiều, tối | 4",
            "Mỗi tối trước khi đi ngủ | 1",
            "Sáng 5ml, chiều 5ml, tối 5ml | 3",
            "sáng 5 ml - chiều 5ml - tối 5 ml | 3",
            "Sáng uống 1 viên, tối uống 1 viên | 2",
            "Sáng 1 viên và tối 1 viên sau ăn | 2",
            "sáng: 1/2 viên; tối: 1/2 viên | 2",
            "Sáng 2,5ml, trưa 2,5ml, chiều 2,5ml, tối 2,5ml | 4",
            "Tối 1 viên | 1",
            "Uống 1 viên nang trước ăn sáng | 1",
            "1 viên sau ăn tối | 1",
            "Uống 1 viên sáng, tối | 2",
            "2 lần/ngày: sáng 1 viên, tối 1 viên | 2",
    })
    void readsTimesPerDay(String text, int times) {
        VietnameseFrequency read = VietnameseFrequency.read(text).orElseThrow();
        assertEquals(times, read.timesPerDay());
        assertEquals(false, read.asNeeded());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Khi cần", "Khi sốt trên 38,5 độ", "khi dau, cach 6 gio", "Mỗi 4–6 giờ khi cần", "Khi khó thở",
            "Khi tiêu chảy", "Khi đi ngoài phân lỏng", "3 lần/ngày khi đau"})
    void readsAsNeeded(String text) {
        VietnameseFrequency read = VietnameseFrequency.read(text).orElseThrow();
        assertTrue(read.asNeeded());
        assertEquals(null, read.timesPerDay());
    }

    /** A wrong count would set wrong reminders, so anything else is left for the person to fill in. */
    @ParameterizedTest
    @ValueSource(strings = {
            "2-3 lần/ngày", "2 – 3 lần mỗi ngày", "2 đến 3 lần/ngày", "2 hoặc 3 lần/ngày", "Mỗi 6-8 giờ",
            "2 ngày 1 lần", "Cách ngày 1 lần", "cách ngày, buổi sáng", "1 lần/tuần", "Mỗi tuần 1 lần vào buổi sáng",
            "Thứ hai buổi sáng", "3 lần/ngày trong 3 ngày, sau đó 1 lần/ngày", "2 lần/ngày, buổi sáng",
            "3 lần", "Sau khi ăn", "Tối đa 4 viên", "Mỗi 5 giờ", "0 lần/ngày", "12 lần/ngày",
            "Sáng 1 viên, tối 2 viên", "2 lần/ngày: sáng 1 viên, tối 2 viên", "Sáng 1 viên, tối 1 gói",
            "Sáng 5ml, tối", "Sáng 1-2 viên, tối 1-2 viên", "Sáng 1 viên rưỡi, tối 1 viên rưỡi",
            "Sáng 1 viên, sáng 1 viên", "Sáng 5ml, tối 5ml trong 3 ngày, sau đó tối 5ml",
            "Tối đa 4 viên, sáng 1 viên", "3 lần/ngày: sáng 5ml, tối 5ml",
            "1 viên sáng, 2 viên tối", "Uống 1-2 viên buổi sáng", "1 viên rưỡi buổi sáng", "Uống 1 viên sau khi ăn",
            "Ngưng thuốc khi đau bụng", "Không uống khi sốt", "after meals", "  "})
    void leavesTheRestForReview(String text) {
        assertTrue(VietnameseFrequency.read(text).isEmpty());
    }
}
