package com.example.carenest

object AppConfig {
    // Set HOST_IP in local.properties when testing on a physical device.
    // "10.0.2.2" works for the Android Emulator.
    const val HOST_IP = BuildConfig.HOST_IP
    val AI_CHAT_ENABLED = BuildConfig.AI_CHAT_ENABLED

    const val BACKEND_URL = BuildConfig.BACKEND_URL
    const val WEBSOCKET_URL = BuildConfig.WEBSOCKET_URL
}
