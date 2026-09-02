package com.example.medicare.feature.booking.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookingCenterViewModelTest {

    @Test
    fun createBooking_ignoresRapidDuplicateSubmitWhileRequestIsInFlight() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completed = CountDownLatch(1)
        val calls = AtomicInteger(0)
        try {
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, method, _ ->
                if (method.name == "createBookingRequest") {
                    calls.incrementAndGet()
                    started.countDown()
                    release.await(2, TimeUnit.SECONDS)
                    completed.countDown()
                    Response.error<ApiResponse<BookingResponse>>(
                        500,
                        "{}".toResponseBody("application/json".toMediaType())
                    )
                } else {
                    error("Only createBookingRequest should be called")
                }
            } as BookingApi
            val viewModel = BookingCenterViewModel(
                BookingRepository(bookingApi),
                unusedSessionManager()
            )
            viewModel.selectDoctor(9L)
            viewModel.updatePatientNote("Cần tư vấn")

            viewModel.createBooking(profileId = 10L, canAccessDoctorWorkspace = false)
            assertEquals(true, started.await(2, TimeUnit.SECONDS))
            viewModel.createBooking(profileId = 10L, canAccessDoctorWorkspace = false)
            assertEquals(1, calls.get())

            release.countDown()
            assertEquals(true, completed.await(2, TimeUnit.SECONDS))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun confirmSchedule_rejectsOversizedNoteBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, _, _ ->
                error("BookingApi should not be called for invalid schedule input")
            } as BookingApi
            val viewModel = BookingCenterViewModel(
                BookingRepository(bookingApi),
                unusedSessionManager()
            )

            viewModel.confirmSchedule(
                bookingId = 7L,
                scheduledAtIso = Instant.now().plusSeconds(3600).toString(),
                confirmedLocation = "Clinic 1",
                confirmedNote = "x".repeat(BookingScheduleValidation.MAX_NOTE_LENGTH + 1),
                canAccessDoctorWorkspace = true,
                requestType = BookingRequestType.OFFLINE_CLINIC
            )
            advanceUntilIdle()

            assertEquals(
                BookingScheduleValidation.NOTE_TOO_LONG_MESSAGE,
                viewModel.uiState.value.error
            )
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private fun unusedSessionManager(): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    return unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager
}
