package com.example.medicare.feature.booking.presentation.doctorworkspace

import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.ConsultationMessage
import com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import java.io.IOException
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.CompletableDeferred

@OptIn(ExperimentalCoroutinesApi::class)
class DoctorWorkspaceViewModelTest {

    @Test
    fun prioritizeDoctorWorkspaceBookings_keepsSeparateBookingChannelsForSamePatient() {
        val online = booking(
            id = 1L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.APPROVED
        )
        val offline = booking(
            id = 2L,
            patientId = 10L,
            type = BookingRequestType.OFFLINE_CLINIC,
            status = BookingStatus.PENDING
        )

        val result = prioritizeDoctorWorkspaceBookings(listOf(online, offline))

        assertEquals(listOf(online.id, offline.id), result.map { it.id })
    }

    @Test
    fun prioritizeDoctorWorkspaceBookings_sortsRestrictedBeforeCompleted() {
        val completed = booking(
            id = 1L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.COMPLETED,
            createdAt = "2026-06-14T10:00:00Z"
        )
        val restricted = booking(
            id = 2L,
            patientId = 11L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.RESTRICTED,
            createdAt = "2026-06-14T09:00:00Z"
        )

        val result = prioritizeDoctorWorkspaceBookings(listOf(completed, restricted))

        assertEquals(listOf(restricted.id, completed.id), result.map { it.id })
    }

    @Test
    fun prioritizeDoctorWorkspaceBookings_keepsHighestPriorityWithinPatientChannel() {
        val completed = booking(
            id = 1L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.COMPLETED,
            createdAt = "2026-06-14T11:00:00Z"
        )
        val pending = booking(
            id = 2L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.PENDING,
            createdAt = "2026-06-14T10:00:00Z"
        )

        val result = prioritizeDoctorWorkspaceBookings(listOf(completed, pending))

        assertEquals(listOf(pending.id), result.map { it.id })
    }

    @Test
    fun approveBooking_updatesBookingAndClearsBusyState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(
                id = 5L,
                patientId = 10L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.PENDING
            )
            val approved = pending.copy(status = BookingStatus.APPROVED)
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                approveResult = Result.success(approved)
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            var successCalled = false
            viewModel.approveBooking(
                id = 5L,
                onSuccess = { successCalled = true },
                onError = { error("unexpected error callback: $it") }
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(BookingStatus.APPROVED, state.bookings.single().status)
            assertTrue(state.busyBookingIds.isEmpty())
            assertTrue(successCalled)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun rejectBooking_surfacesErrorAndClearsBusyState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(
                id = 8L,
                patientId = 20L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.PENDING
            )
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                rejectError = IllegalStateException("Không thể từ chối lúc này")
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            var errorMessage: String? = null
            viewModel.rejectBooking(
                id = 8L,
                reason = "Busy",
                onSuccess = { error("unexpected success callback") },
                onError = { errorMessage = it }
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Không thể từ chối lúc này", errorMessage)
            assertEquals("Không thể từ chối lúc này", state.error)
            assertTrue(state.busyBookingIds.isEmpty())
            assertEquals(BookingStatus.PENDING, state.bookings.single().status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadBookings_ignoresStaleResponseAfterNewerRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<Unit>()
            var calls = 0
            val stale = booking(
                id = 1L,
                patientId = 10L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.PENDING
            )
            val fresh = booking(
                id = 2L,
                patientId = 11L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.APPROVED
            )
            val repository = FakeDoctorWorkspaceBookingDataSource(
                getDoctorBookingsHandler = {
                    if (calls++ == 0) {
                        staleGate.await()
                        listOf(stale)
                    } else {
                        listOf(fresh)
                    }
                }
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            testScheduler.runCurrent()

            viewModel.loadBookings()
            advanceUntilIdle()
            assertEquals(listOf(fresh.id), viewModel.uiState.value.bookings.map { it.id })

            staleGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(fresh.id), viewModel.uiState.value.bookings.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadBookings_userMessage_masksIOExceptionWithUrlInState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/doctor/bookings")
            val repository = FakeDoctorWorkspaceBookingDataSource(
                getDoctorBookingsError = ioException
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Có lỗi xảy ra", state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun approveBooking_userMessage_masksIOExceptionWithUrlInCallbackAndState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(
                id = 5L,
                patientId = 10L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.PENDING
            )
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/doctor/bookings/5/approve")
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                approveResult = Result.failure(ioException)
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            var errorMessage: String? = null
            viewModel.approveBooking(
                id = 5L,
                onSuccess = { error("unexpected success callback") },
                onError = { errorMessage = it }
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Có lỗi xảy ra", errorMessage)
            assertEquals("Có lỗi xảy ra", state.error)
            assertTrue(state.busyBookingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun confirmSchedule_userMessage_masksIOExceptionWithUrlInCallbackAndState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(
                id = 6L,
                patientId = 10L,
                type = BookingRequestType.OFFLINE_CLINIC,
                status = BookingStatus.PENDING
            )
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/doctor/bookings/6/confirm")
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                confirmScheduleError = ioException
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            var errorMessage: String? = null
            viewModel.confirmSchedule(
                id = 6L,
                scheduledAtIso = Instant.now().plusSeconds(3600).toString(),
                confirmedLocation = "Clinic 1",
                confirmedNote = null,
                requestType = pending.requestType,
                onSuccess = { error("unexpected success callback") },
                onError = { errorMessage = it }
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Không thể xác nhận lịch", errorMessage)
            assertEquals("Không thể xác nhận lịch", state.error)
            assertTrue(state.busyBookingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun rejectBooking_userMessage_masksIOExceptionWithUrlInCallbackAndState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(
                id = 8L,
                patientId = 20L,
                type = BookingRequestType.ONLINE_CHAT,
                status = BookingStatus.PENDING
            )
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/doctor/bookings/8/reject")
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                rejectError = ioException
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            var errorMessage: String? = null
            viewModel.rejectBooking(
                id = 8L,
                reason = "Busy",
                onSuccess = { error("unexpected success callback") },
                onError = { errorMessage = it }
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Có lỗi xảy ra", errorMessage)
            assertEquals("Có lỗi xảy ra", state.error)
            assertTrue(state.busyBookingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun prioritizeDoctorWorkspaceBookings_retainsDistinctFamilyHealthProfileBookingsForSamePatientAndChannel() {
        val bookingProfile1 = booking(
            id = 1L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.PENDING,
            healthProfileId = 100L
        )
        val bookingProfile2 = booking(
            id = 2L,
            patientId = 10L,
            type = BookingRequestType.ONLINE_CHAT,
            status = BookingStatus.PENDING,
            healthProfileId = 200L
        )

        val result = prioritizeDoctorWorkspaceBookings(listOf(bookingProfile1, bookingProfile2))

        assertEquals(setOf(bookingProfile1.id, bookingProfile2.id), result.map { it.id }.toSet())
        assertEquals(2, result.size)
    }

    @Test
    fun approveBooking_ignoresDuplicateSubmissionForSameBooking() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(5L, 10L, BookingRequestType.ONLINE_CHAT, BookingStatus.PENDING)
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                approveResult = Result.success(pending.copy(status = BookingStatus.APPROVED))
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            viewModel.approveBooking(5L, onSuccess = {}, onError = { error(it) })
            viewModel.approveBooking(5L, onSuccess = {}, onError = { error(it) })
            advanceUntilIdle()

            assertEquals(1, repository.approveCalls)
            assertTrue(viewModel.uiState.value.busyBookingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun confirmSchedule_rejectsNonPositiveBookingIdBeforeValidationOrNetwork() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeDoctorWorkspaceBookingDataSource()
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()
            var callbackMessage: String? = null

            viewModel.confirmSchedule(
                id = 0L,
                scheduledAtIso = "not-a-timestamp",
                confirmedLocation = null,
                confirmedNote = null,
                requestType = BookingRequestType.OFFLINE_CLINIC,
                onSuccess = { error("unexpected success") },
                onError = { callbackMessage = it }
            )

            assertEquals("Yêu cầu đặt lịch không hợp lệ", callbackMessage)
            assertEquals("Yêu cầu đặt lịch không hợp lệ", viewModel.uiState.value.error)
            assertEquals(0, repository.confirmScheduleCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun approveBooking_releasesActionClaimWhenRepositoryFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pending = booking(9L, 10L, BookingRequestType.ONLINE_CHAT, BookingStatus.PENDING)
            val repository = FakeDoctorWorkspaceBookingDataSource(
                doctorBookings = listOf(pending),
                approveError = IllegalStateException("temporary")
            )
            val viewModel = DoctorWorkspaceViewModel(repository)
            advanceUntilIdle()

            viewModel.approveBooking(9L, onSuccess = { error("unexpected success") }, onError = {})
            advanceUntilIdle()
            viewModel.approveBooking(9L, onSuccess = { error("unexpected success") }, onError = {})
            advanceUntilIdle()

            assertEquals(2, repository.approveCalls)
            assertTrue(viewModel.uiState.value.busyBookingIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }
    private fun booking(
        id: Long,
        patientId: Long,
        type: BookingRequestType,
        status: BookingStatus,
        createdAt: String = "2026-06-14T08:00:00Z",
        healthProfileId: Long? = null
    ): BookingResponse {
        return BookingResponse(
            id = id,
            patientId = patientId,
            patientFullName = "Patient $patientId",
            patientAvatarUrl = null,
            doctorId = 99L,
            requestType = type,
            status = status,
            note = "Need care",
            createdAt = createdAt,
            healthProfileId = healthProfileId
        )
    }
}

private class FakeDoctorWorkspaceBookingDataSource(
    private val doctorBookings: List<BookingResponse> = emptyList(),
    private val getDoctorBookingsHandler: (suspend () -> List<BookingResponse>)? = null,
    private val getDoctorBookingsError: Exception? = null,
    private val approveResult: Result<BookingResponse> = Result.failure(IllegalStateException("approve not configured")),
    private val approveError: Exception? = null,
    private val confirmScheduleResult: BookingResponse? = null,
    private val confirmScheduleError: Exception? = null,
    private val rejectResult: BookingResponse? = null,
    private val rejectError: Exception? = null,
) : BookingDataSource {
    override suspend fun getDoctors(): List<DoctorSummary> = emptyList()
    override suspend fun getMyBookings(): List<BookingResponse> = emptyList()
    override suspend fun getDoctorBookings(): List<BookingResponse> {
        getDoctorBookingsHandler?.let { return it() }
        getDoctorBookingsError?.let { throw it }
        return doctorBookings
    }
    var approveCalls = 0
    var confirmScheduleCalls = 0

    override suspend fun approveBooking(bookingId: Long): Result<BookingResponse> {
        approveCalls++
        approveError?.let { throw it }
        return approveResult
    }
    override suspend fun confirmSchedule(
        bookingId: Long,
        scheduledAtIso: String,
        confirmedLocation: String?,
        confirmedNote: String?
    ): BookingResponse {
        confirmScheduleCalls++
        confirmScheduleError?.let { throw it }
        return confirmScheduleResult ?: error("confirmSchedule not configured")
    }
    override suspend fun rejectBooking(bookingId: Long, rejectionReason: String): BookingResponse {
        rejectError?.let { throw it }
        return rejectResult ?: error("rejectResult not configured")
    }
    override suspend fun provisionConsultationThread(bookingId: Long): Result<ConsultationThreadResponse> =
        error("provisionConsultationThread not expected")
    override suspend fun getConsultationMessages(threadId: Long): Result<List<ConsultationMessage>> =
        error("getConsultationMessages not expected")
    override suspend fun completeConsultation(bookingId: Long): Result<BookingResponse> =
        error("completeConsultation not expected")
    override suspend fun restrictMessaging(bookingId: Long): Result<BookingResponse> =
        error("restrictMessaging not expected")
    override suspend fun unrestrictMessaging(bookingId: Long): Result<BookingResponse> =
        error("unrestrictMessaging not expected")
}
