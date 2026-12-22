package com.medicare.backend.features.aichat.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatInputSanitizerTest {

    private final AiChatInputSanitizer sanitizer = new AiChatInputSanitizer();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Gọi 0912 345 678 giúp tôi|Gọi [số điện thoại] giúp tôi",
            "sđt +84 912.345.678|sđt [số điện thoại]",
            "số 0912345678, bé sốt|số [số điện thoại], bé sốt",
            "CCCD 079203001234 của bé|CCCD [số giấy tờ] của bé",
            "CMND 123456789|CMND [số giấy tờ]",
            "mail a.b@example.test nhé|mail [email] nhé",
            "thẻ DN4797912345678 hết hạn|thẻ [mã BHYT] hết hạn"})
    void redactsPersonalNumbers(String input, String expected) {
        AiChatInputSanitizer.Result result = sanitizer.sanitize(input);
        assertEquals(expected, result.text());
        assertTrue(result.redacted());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bé sốt 38,5 độ",
            "Bé nặng 12,5 kg",
            "Khám ngày 12/12/2026",
            "Bé 18 tháng",
            "Huyết áp 140/90",
            "Uống 2 lần mỗi ngày",
            "Amoxicillin 250mg lúc 08:00"})
    void keepsNumbersThatAreNotPersonal(String input) {
        AiChatInputSanitizer.Result result = sanitizer.sanitize(input);
        assertEquals(input, result.text());
        assertFalse(result.redacted());
    }

    @Test
    void redactsEveryOccurrence() {
        AiChatInputSanitizer.Result result = sanitizer.sanitize("0912345678 hoặc 0987654321");
        assertEquals("[số điện thoại] hoặc [số điện thoại]", result.text());
    }
}
