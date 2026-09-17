package com.example.medicare.feature.appointment.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.appointment.data.remote.AppointmentApi
import com.example.medicare.feature.appointment.data.remote.AppointmentResponse
import com.example.medicare.feature.appointment.data.remote.CreateAppointmentRequest
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AppointmentViewModelTest {
    @Test
    fun fetchAppointments_consumesAllPagesBeforeSplittingUpcomingAndHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val appointments = (51L downTo 1L).map { id ->
                AppointmentResponse(
                    id = id,
                    healthProfileId = 42L,
                    doctorName = "Doctor $id",
                    hospitalName = "Hospital $id",
                    address = null,
                    appointmentDate = "2020-09-01T10:00:00Z",
                    status = "COMPLETED",
                    notes = null,
                    resultNotes = null,
                    createdAt = null,
                    updatedAt = null,
                )
            }
            val api = FakeAppointmentApi(appointments = appointments)
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.fetchAppointments(profileId = 42L)
            advanceUntilIdle()

            assertEquals(listOf(0, 1), api.appointmentPageRequests)
            val state = viewModel.appointmentState.value as AppointmentState.Success
            assertEquals((51L downTo 1L).toList(), state.appointmentHistory.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createAppointmentValidation_rejectsPastOrMalformedInput() {
        val now = java.time.Instant.parse("2026-09-02T10:00:00Z")


        assertEquals(
            "Thời gian hẹn không hợp lệ",
            validateAppointmentCreateInput(42L, "Hospital", "Doctor", "not-a-timestamp", null, null, now)
        )
        assertEquals(
            "Thời gian hẹn phải nằm trong tương lai",
            validateAppointmentCreateInput(42L, "Hospital", "Doctor", "2026-09-02T10:00:00Z", null, null, now)
        )
    }

    @Test
    fun createAppointmentValidation_acceptsValidInputAndRejectsOversizedPayload() {
        val now = java.time.Instant.parse("2026-09-02T10:00:00Z")
        assertNull(
            validateAppointmentCreateInput(
                profileId = 42L,
                hospitalName = " Hospital ",
                doctorName = " Doctor ",
                isoDate = "2026-09-02T11:00:00Z",
                address = " Room 2 ",
                notes = " Follow up ",
                now = now,
            )
        )
        assertEquals(
            "Địa chỉ không được vượt quá 500 ký tự",
            validateAppointmentCreateInput(42L, "Hospital", "Doctor", "2026-09-02T11:00:00Z", "x".repeat(501), null, now)
        )
    }

    @Test
    fun cancelAppointment_exposesFailureInsteadOfSilentlyKeepingStaleState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAppointmentApi(
                cancelResponse = Response.success(
                    ApiResponse<AppointmentResponse>(
                        success = false,
                        message = "cancel unavailable",
                    )
                )
            )
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.cancelAppointment(appointmentId = 11L, profileId = 42L)
            advanceUntilIdle()

            assertEquals("cancel unavailable", viewModel.actionError.value)
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun duplicateCancel_whileFirstRequestIsPending_callsApiOnceAndReleasesGuard() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val pendingResponse = CompletableDeferred<Response<ApiResponse<AppointmentResponse>>>()
            val api = FakeAppointmentApi().apply {
                cancelCompletable = pendingResponse
            }
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.cancelAppointment(appointmentId = 11L, profileId = 42L)
            viewModel.cancelAppointment(appointmentId = 11L, profileId = 42L)
            runCurrent()

            assertEquals(1, api.cancelCallCount)
            assertTrue(viewModel.isActionLoading.value)

            pendingResponse.complete(successResponse())
            advanceUntilIdle()

            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun cancelAndComplete_rejectInvalidIdsBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAppointmentApi()
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.cancelAppointment(appointmentId = 0L, profileId = 42L)
            advanceUntilIdle()

            assertEquals(0, api.cancelCallCount)
            assertEquals("Lịch hẹn không hợp lệ", viewModel.actionError.value)

            viewModel.completeAppointment(appointmentId = 0L, profileId = 42L)
            advanceUntilIdle()

            assertEquals(0, api.completeCallCount)
            assertEquals("Lịch hẹn không hợp lệ", viewModel.actionError.value)

            viewModel.cancelAppointment(appointmentId = 11L, profileId = 0L)
            advanceUntilIdle()
            viewModel.completeAppointment(appointmentId = 11L, profileId = 0L)
            advanceUntilIdle()

            assertEquals(0, api.cancelCallCount)
            assertEquals(0, api.completeCallCount)
            assertEquals("Chưa chọn hồ sơ sức khỏe hợp lệ", viewModel.actionError.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completeAppointment_exposesFailureInsteadOfSilentlyKeepingStaleState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeAppointmentApi(
                completeResponse = Response.success(
                    ApiResponse<AppointmentResponse>(
                        success = false,
                        message = "complete unavailable",
                    )
                )
            )
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.completeAppointment(appointmentId = 11L, profileId = 42L)
            advanceUntilIdle()

            assertEquals("complete unavailable", viewModel.actionError.value)
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchAppointments_userMessage_masksIOExceptionWithUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/appointments")
            val api = FakeAppointmentApi(getAppointmentsError = ioException)
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.fetchAppointments(profileId = 42L)
            advanceUntilIdle()

            assertEquals(AppointmentState.Error("Không thể tải lịch hẹn"), viewModel.appointmentState.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createAppointment_userMessage_masksIOExceptionWithUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/appointments/create")
            val api = FakeAppointmentApi(createError = ioException)
            val viewModel = AppointmentViewModel(api, dispatcher)

            var errorMessage: String? = null
            var successCalled = false
            viewModel.createAppointment(
                profileId = 42L,
                hospitalName = "Bệnh viện A",
                doctorName = "Bác sĩ B",
                isoDate = "2029-09-01T10:00:00Z",
                address = "123 Street",
                notes = null,
                onSuccess = { successCalled = true },
                onError = { errorMessage = it }
            )
            advanceUntilIdle()

            assertEquals("Không thể tạo lịch hẹn", errorMessage)
            assertFalse(successCalled)
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createAppointment_exposesFailureInActionErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = AppointmentViewModel(FakeAppointmentApi(createError = IllegalStateException("create failed")), dispatcher)
            viewModel.createAppointment(42L, "Hospital", "Doctor", "2029-09-01T10:00:00Z", null, null, {}, {})
            advanceUntilIdle()
            assertEquals("create failed", viewModel.actionError.value)
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun fetchAppointments_ignoresStaleResponseAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleResponse = CompletableDeferred<Response<ApiResponse<List<AppointmentResponse>>>>()
            val currentAppointment = AppointmentResponse(
                id = 20L,
                healthProfileId = 20L,
                doctorName = "Doctor B",
                hospitalName = "Hospital B",
                address = "Address B",
                appointmentDate = "2029-09-01T10:00:00+07:00",
                status = "SCHEDULED",
                notes = null,
                resultNotes = null,
                createdAt = null,
                updatedAt = null
            )
            val api = FakeAppointmentApi().apply {
                getAppointmentsHandler = { profileId ->
                    if (profileId == 10L) staleResponse.await()
                    else Response.success(ApiResponse(success = true, data = listOf(currentAppointment)))
                }
            }
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.fetchAppointments(10L)
            runCurrent()
            viewModel.fetchAppointments(20L)
            advanceUntilIdle()

            val currentState = viewModel.appointmentState.value as AppointmentState.Success
            assertEquals(listOf(20L), currentState.upcomingAppointments.map { it.id })

            staleResponse.complete(
                Response.success(
                    ApiResponse(
                        success = true,
                        data = listOf(currentAppointment.copy(id = 10L, healthProfileId = 10L))
                    )
                )
            )
            advanceUntilIdle()

            val finalState = viewModel.appointmentState.value as AppointmentState.Success
            assertEquals(listOf(20L), finalState.upcomingAppointments.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun fetchAppointments_sortsByParsedTemporalInstantNotLexicographically() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val upcoming1 = AppointmentResponse(
                id = 1L,
                healthProfileId = 42L,
                doctorName = "Doctor A",
                hospitalName = "Hospital A",
                address = "Address A",
                appointmentDate = "2029-09-01T10:00:00+07:00",
                status = "SCHEDULED",
                notes = null,
                resultNotes = null,
                createdAt = null,
                updatedAt = null
            )
            val upcoming2 = AppointmentResponse(
                id = 2L,
                healthProfileId = 42L,
                doctorName = "Doctor B",
                hospitalName = "Hospital B",
                address = "Address B",
                appointmentDate = "2029-09-01T04:00:00Z",
                status = "SCHEDULED",
                notes = null,
                resultNotes = null,
                createdAt = null,
                updatedAt = null
            )

            val api = FakeAppointmentApi(appointments = listOf(upcoming1, upcoming2))
            val viewModel = AppointmentViewModel(api, dispatcher)

            viewModel.fetchAppointments(profileId = 42L)
            advanceUntilIdle()

            val state = viewModel.appointmentState.value as AppointmentState.Success
            assertEquals(listOf(1L, 2L), state.upcomingAppointments.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun fetchAppointments_filtersInvalidAndCrossProfileRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val valid = AppointmentResponse(
                id = 1L,
                healthProfileId = 42L,
                doctorName = "Doctor A",
                hospitalName = "Hospital A",
                address = "Address A",
                appointmentDate = "2029-09-01T10:00:00+07:00",
                status = "SCHEDULED",
                notes = null,
                resultNotes = null,
                createdAt = null,
                updatedAt = null,
            )
            val invalidId = valid.copy(id = 0L)
            val crossProfile = valid.copy(id = 2L, healthProfileId = 99L)
            val viewModel = AppointmentViewModel(
                FakeAppointmentApi(appointments = listOf(invalidId, crossProfile, valid)),
                dispatcher,
            )

            viewModel.fetchAppointments(profileId = 42L)
            advanceUntilIdle()

            val state = viewModel.appointmentState.value as AppointmentState.Success
            assertEquals(listOf(1L), state.upcomingAppointments.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeAppointmentApi(
    private val getAppointmentsError: Throwable? = null,
    private val appointments: List<AppointmentResponse> = emptyList(),
    private val createError: Throwable? = null,
    private val cancelResponse: Response<ApiResponse<AppointmentResponse>> = successResponse(),
    private val completeResponse: Response<ApiResponse<AppointmentResponse>> = successResponse(),
) : AppointmentApi {
    var cancelCallCount = 0
    var completeCallCount = 0
    val appointmentPageRequests = mutableListOf<Int>()
    var cancelCompletable: CompletableDeferred<Response<ApiResponse<AppointmentResponse>>>? = null
    var getAppointmentsHandler: (suspend (Long) -> Response<ApiResponse<List<AppointmentResponse>>>)? = null
    override suspend fun getAppointments(
        profileId: Long,
    ): Response<ApiResponse<List<AppointmentResponse>>> {
        getAppointmentsError?.let { throw it }
        getAppointmentsHandler?.let { return it(profileId) }
        return Response.success(ApiResponse(success = true, data = appointments))
    }

    override suspend fun getAppointmentsPage(
        profileId: Long,
        page: Int,
        size: Int,
    ): Response<ApiResponse<PageResponse<AppointmentResponse>>> {
        appointmentPageRequests += page
        val response = getAppointments(profileId)
        val envelope = response.body()
        val records = envelope?.data.orEmpty()
        val totalPages = if (records.isEmpty()) 0 else (records.size + size - 1) / size
        val content = records.drop(page * size).take(size)
        return Response.success(
            ApiResponse(
                success = response.isSuccessful && envelope?.success == true,
                data = PageResponse(
                    content = content,
                    page = page,
                    size = size,
                    totalElements = records.size.toLong(),
                    totalPages = totalPages,
                    last = page + 1 >= totalPages,
                ),
                message = envelope?.message,
            )
        )
    }

    override suspend fun createAppointment(
        request: CreateAppointmentRequest,
    ): Response<ApiResponse<AppointmentResponse>> {
        createError?.let { throw it }
        return successResponse()
    }

    override suspend fun cancelAppointment(
        appointmentId: Long,
    ): Response<ApiResponse<AppointmentResponse>> {
        cancelCallCount++
        cancelCompletable?.let { return it.await() }
        return cancelResponse
    }

    override suspend fun completeAppointment(
        appointmentId: Long,
    ): Response<ApiResponse<AppointmentResponse>> {
        completeCallCount++
        return completeResponse
    }



}

private fun successResponse(): Response<ApiResponse<AppointmentResponse>> = Response.success(
    ApiResponse(success = true, data = null)
)
