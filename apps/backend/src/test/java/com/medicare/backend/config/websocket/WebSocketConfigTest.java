package com.medicare.backend.config.websocket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebSocketConfigTest {

    @Test
    void parseAllowedOriginPatterns_trimsAndRejectsBlankEntries() {
        assertThat(WebSocketConfig.parseAllowedOriginPatterns(
                " http://localhost:8081, ,https://app.medicare.example "))
                .containsExactly("http://localhost:8081", "https://app.medicare.example");
    }

    @Test
    void parseAllowedOriginPatterns_isEmptyWhenProductionAllowlistIsMissing() {
        assertThat(WebSocketConfig.parseAllowedOriginPatterns("  ")).isEmpty();
        assertThat(WebSocketConfig.parseAllowedOriginPatterns(null)).isEmpty();
    }
}
