package com.example.medicare.feature.appointment.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.appointment.data.remote.AppointmentApi
import com.example.medicare.feature.appointment.data.remote.AppointmentResponse
import com.example.medicare.feature.appointment.data.remote.CreateAppointmentRequest
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AppointmentViewModelTest {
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
                isoDate = "2026-09-01T10:00:00Z",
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
}

private class FakeAppointmentApi(
    private val getAppointmentsError: Throwable? = null,
    private val createError: Throwable? = null,
    private val cancelResponse: Response<ApiResponse<AppointmentResponse>> = successResponse(),
    private val completeResponse: Response<ApiResponse<AppointmentResponse>> = successResponse(),
) : AppointmentApi {
    override suspend fun getAppointments(
        profileId: Long,
    ): Response<ApiResponse<List<AppointmentResponse>>> {
        getAppointmentsError?.let { throw it }
        return Response.success(ApiResponse(success = true, data = emptyList()))
    }

    override suspend fun createAppointment(
        request: CreateAppointmentRequest,
    ): Response<ApiResponse<AppointmentResponse>> {
        createError?.let { throw it }
        return successResponse()
    }

    override suspend fun cancelAppointment(
        appointmentId: Long,
    ): Response<ApiResponse<AppointmentResponse>> = cancelResponse

    override suspend fun completeAppointment(
        appointmentId: Long,
    ): Response<ApiResponse<AppointmentResponse>> = completeResponse
}

private fun successResponse(): Response<ApiResponse<AppointmentResponse>> = Response.success(
    ApiResponse(success = true, data = null)
)
