package com.example.medicare.feature.chat.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.ConsultationThreadInboxResponse
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConsultationInboxViewModelTest {

    @Test
    fun loadMore_appendsNextPageWithoutDuplicates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val first = thread(1L)
            val second = thread(2L)
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, method, arguments ->
                when (method.name) {
                    "getConsultationInboxPage" -> {
                        val page = arguments!![0] as Int
                        val size = arguments[1] as Int
                        val content = if (page == 0) listOf(first) else listOf(first, second)
                        ApiResponse(
                            success = true,
                            data = PageResponse(content, page, size, 2L, 2, page > 0),
                            message = "ok"
                        )
                    }
                    else -> error("Unexpected BookingApi method: ${method.name}")
                }
            } as BookingApi
            val viewModel = ConsultationInboxViewModel(BookingRepository(bookingApi))

            viewModel.loadInbox()
            advanceUntilIdle()
            viewModel.loadMore()
            advanceUntilIdle()

            assertEquals(listOf(first, second), viewModel.uiState.value.threads)
            assertEquals(1, viewModel.uiState.value.page)
            assertEquals(true, viewModel.uiState.value.lastPage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun thread(id: Long) = ConsultationThreadInboxResponse(
        id = id,
        latestBookingId = id + 100,
        patientId = 10L,
        patientFullName = "Patient",
        patientAvatarUrl = null,
        doctorId = 20L,
        doctorFullName = "Doctor",
        doctorAvatarUrl = null,
        status = BookingStatus.ACTIVE
    )
}
