package com.medicare.backend.features.ocr.controller;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class OcrImageRequestLimitFilterTest {
    private MockHttpServletRequest request(byte[] body) {
        var request = new MockHttpServletRequest("POST", "/api/v1/ocr/image");
        request.setContextPath("/api/v1");
        request.setContent(body);
        return request;
    }

    @Test void rejectsOversizeBeforeParsing() throws Exception {
        var response = new MockHttpServletResponse();
        var called = new AtomicBoolean();
        new OcrImageRequestLimitFilter().doFilter(request(new byte[1500001]), response,
                (req, res) -> called.set(true));
        assertEquals(413, response.getStatus());
        assertFalse(called.get());
    }

    @Test void passesBoundedBodyUnchanged() throws Exception {
        byte[] body = "{\"consentGiven\":true}".getBytes(StandardCharsets.UTF_8);
        var called = new AtomicBoolean();
        new OcrImageRequestLimitFilter().doFilter(request(body), new MockHttpServletResponse(), (req, res) -> {
            assertArrayEquals(body, req.getInputStream().readAllBytes());
            called.set(true);
        });
        assertTrue(called.get());
    }
}
