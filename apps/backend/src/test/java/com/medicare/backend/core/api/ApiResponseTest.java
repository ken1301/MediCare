package com.medicare.backend.core.api;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiResponseTest {

    @Test
    void errorWithDetailsPreservesLegacyMessageAndExposesStructuredErrors() {
        Map<String, String> errors = Map.of("email", "Email không được để trống");

        ApiResponse<Void> response = ApiResponse.error("Dữ liệu không hợp lệ", errors);

        assertEquals("Dữ liệu không hợp lệ: {email=Email không được để trống}", response.getMessage());
        assertEquals(errors, response.getErrors());
    }
}