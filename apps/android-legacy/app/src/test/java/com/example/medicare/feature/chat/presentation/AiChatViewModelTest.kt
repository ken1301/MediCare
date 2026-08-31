package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.chat.data.remote.AiChatApi
import com.example.medicare.feature.chat.data.remote.AiChatReply
import com.example.medicare.feature.chat.data.remote.AiChatRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AiChatViewModelTest {

    @Test
    fun sendMessage_masksTransportExceptionBeforeDisplayingIt() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sensitiveDetails = "Connection refused to http://internal-ai.local:8080/chat?token=secret"
            val api = object : AiChatApi {
                override suspend fun chatWithAi(
                    request: AiChatRequest
                ): Response<ApiResponse<AiChatReply>> {
                    throw IllegalStateException(sensitiveDetails)
                }
            }
            val viewModel = AiChatViewModel(api)

            viewModel.sendMessage("Tôi cần trợ giúp", consentGiven = true)
            advanceUntilIdle()

            val errorMessage = viewModel.messages.value.last().text
            assertEquals("Không thể kết nối đến máy chủ AI. Vui lòng thử lại sau.", errorMessage)
            assertFalse(errorMessage.contains("internal-ai.local"))
            assertFalse(errorMessage.contains("secret"))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun sendMessage_withoutConsent_refusesApiCallAndAppendsConsentWarning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var apiCalled = false
            val api = object : AiChatApi {
                override suspend fun chatWithAi(
                    request: AiChatRequest
                ): Response<ApiResponse<AiChatReply>> {
                    apiCalled = true
                    throw IllegalStateException("Should not be called")
                }
            }
            val viewModel = AiChatViewModel(api)

            viewModel.sendMessage("Tôi cần trợ giúp", consentGiven = false)
            advanceUntilIdle()

            assertFalse(apiCalled)
            val errorMessage = viewModel.messages.value.last().text
            assertTrue(errorMessage.contains("đồng ý"))
        } finally {
            Dispatchers.resetMain()
        }
    }
}