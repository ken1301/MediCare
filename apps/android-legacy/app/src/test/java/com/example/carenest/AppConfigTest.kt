package com.example.carenest

import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {
    @Test
    fun backendUrl_endsWithTrailingSlash() {
        assertTrue(AppConfig.BACKEND_URL.endsWith("/"))
    }

    @Test
    fun websocketUrl_usesWebSocketScheme() {
        assertTrue(AppConfig.WEBSOCKET_URL.startsWith("ws://") || AppConfig.WEBSOCKET_URL.startsWith("wss://"))
    }
}
