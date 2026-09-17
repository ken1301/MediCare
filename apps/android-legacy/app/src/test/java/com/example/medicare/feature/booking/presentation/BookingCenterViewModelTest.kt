package com.example.medicare.feature.booking.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.validation.BookingRequestValidation
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
    fun createBooking_rejectsOversizedPayloadBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, _, _ ->
                error("BookingApi should not be called for invalid booking input")
            } as BookingApi
            val viewModel = BookingCenterViewModel(
                BookingRepository(bookingApi),
                unusedSessionManager(),
                ioDispatcher = dispatcher
            )
            viewModel.selectDoctor(9L)
            viewModel.updatePatientNote("x".repeat(BookingRequestValidation.MAX_PATIENT_NOTE_LENGTH + 1))
            viewModel.createBooking(profileId = 10L, canAccessDoctorWorkspace = false)
            assertEquals(
                BookingRequestValidation.PATIENT_NOTE_TOO_LONG_MESSAGE,
                viewModel.uiState.value.error
            )

            viewModel.updatePatientNote("Cần tư vấn")
            viewModel.updatePreferredSchedule("x".repeat(BookingRequestValidation.MAX_PREFERRED_SCHEDULE_LENGTH + 1))
            viewModel.createBooking(profileId = 10L, canAccessDoctorWorkspace = false)
            assertEquals(
                BookingRequestValidation.PREFERRED_SCHEDULE_TOO_LONG_MESSAGE,
                viewModel.uiState.value.error
            )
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
    @Test
    fun refresh_ignoresStalePatientBookingResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val firstStarted = CountDownLatch(1)
        val staleGate = CountDownLatch(1)
        val secondFinished = CountDownLatch(1)
        val patientCalls = AtomicInteger(0)
        try {
            val stale = booking(1L)
            val fresh = booking(2L)
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, method, arguments ->
                when (method.name) {
                    "getDoctorsPage" -> ApiResponse(
                        success = true,
                        data = PageResponse<DoctorSummary>(emptyList(), 0, 30, 0L, 0, true)
                    )
                    "getPatientBookingsPage" -> {
                        assertEquals(0, arguments!![0] as Int)
                        if (patientCalls.incrementAndGet() == 1) {
                            firstStarted.countDown()
                            staleGate.await(2, TimeUnit.SECONDS)
                            ApiResponse(
                                success = true,
                                data = PageResponse(listOf(stale), 0, 30, 1L, 1, true)
                            )
                        } else {
                            secondFinished.countDown()
                            ApiResponse(
                                success = true,
                                data = PageResponse(listOf(fresh), 0, 30, 1L, 1, true)
                            )
                        }
                    }
                    else -> error("Unexpected BookingApi method: ${method.name}")
                }
            } as BookingApi
            val viewModel = BookingCenterViewModel(
                BookingRepository(bookingApi),
                unusedSessionManager()
            )

            viewModel.refresh(canAccessDoctorWorkspace = false)
            assertEquals(true, firstStarted.await(2, TimeUnit.SECONDS))
            viewModel.refresh(canAccessDoctorWorkspace = false)
            assertEquals(true, secondFinished.await(2, TimeUnit.SECONDS))

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (viewModel.uiState.value.patientBookings.map { it.id } != listOf(fresh.id) && System.nanoTime() < deadline) {
                Thread.sleep(10)
            }
            assertEquals(listOf(fresh.id), viewModel.uiState.value.patientBookings.map { it.id })

            staleGate.countDown()
            Thread.sleep(50)
            assertEquals(listOf(fresh.id), viewModel.uiState.value.patientBookings.map { it.id })
        } finally {
            staleGate.countDown()
            Dispatchers.resetMain()
        }
    }

    private fun booking(id: Long) = BookingResponse(
        id = id,
        patientId = 10L,
        patientFullName = "Patient",
        patientAvatarUrl = null,
        doctorId = 20L,
        requestType = BookingRequestType.OFFLINE_CLINIC,
        status = BookingStatus.PENDING,
        note = "Need care"
    )
}

private fun unusedSessionManager(): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    return unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager
}
