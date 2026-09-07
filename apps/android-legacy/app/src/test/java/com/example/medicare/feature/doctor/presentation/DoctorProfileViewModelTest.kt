package com.example.medicare.feature.doctor.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.doctor.data.remote.DoctorApi
import com.example.medicare.feature.doctor.data.repository.DoctorRepository
import com.example.medicare.feature.doctor.domain.model.DoctorPublicProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DoctorProfileViewModelTest {

    @Test
    fun loadProfile_invalidDoctorId_failsClosedWithoutRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val fakeApi = FakeDoctorApi()
            val repository = DoctorRepository(fakeApi)
            val viewModel = DoctorProfileViewModel(doctorId = 0L, repository = repository)

            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertNull(state.profile)
            assertEquals("Không thể mở hồ sơ bác sĩ", state.error)
            assertEquals(0, fakeApi.calls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_ioExceptionWithInternalUrl_resultsInIsLoadingFalseProfileNullAndErrorFallbackWithoutUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val fakeApi = FakeDoctorApi().apply {
                throwable = IOException("Failed to connect to http://internal-service.local:8080/api/v1/doctors/123/profile")
            }
            val repository = DoctorRepository(fakeApi)
            val viewModel = DoctorProfileViewModel(doctorId = 123L, repository = repository)

            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertNull(state.profile)
            assertEquals("Lỗi tải hồ sơ", state.error)
            assertFalse(state.error?.contains("http://") == true)
            assertFalse(state.error?.contains("internal-service") == true)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_successResponse_resultsInIsLoadingFalseProfilePopulatedAndErrorNull() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val expectedProfile = DoctorPublicProfile(
                id = 123L,
                fullName = "Dr. John Doe",
                specialty = "Cardiology",
                hospitalName = "General Hospital",
                isVerified = true
            )
            val fakeApi = FakeDoctorApi().apply {
                response = Response.success(
                    ApiResponse(
                        success = true,
                        data = expectedProfile,
                        message = "Success"
                    )
                )
            }
            val repository = DoctorRepository(fakeApi)
            val viewModel = DoctorProfileViewModel(doctorId = 123L, repository = repository)

            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(expectedProfile, state.profile)
            assertNull(state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_retryAfterFailure_populatesProfileSuccessfully() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val fakeApi = FakeDoctorApi().apply {
                throwable = IOException("Failed to connect to http://internal-service.local:8080/api/v1/doctors/123/profile")
            }
            val repository = DoctorRepository(fakeApi)
            val viewModel = DoctorProfileViewModel(doctorId = 123L, repository = repository)

            advanceUntilIdle()

            assertEquals("Lỗi tải hồ sơ", viewModel.uiState.value.error)

            val expectedProfile = DoctorPublicProfile(
                id = 123L,
                fullName = "Dr. Jane Smith",
                specialty = "Pediatrics",
                hospitalName = "Children Hospital",
                isVerified = true
            )
            fakeApi.throwable = null
            fakeApi.response = Response.success(
                ApiResponse(
                    success = true,
                    data = expectedProfile,
                    message = "Success"
                )
            )

            viewModel.loadProfile()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(expectedProfile, state.profile)
            assertNull(state.error)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeDoctorApi : DoctorApi {
    var response: Response<ApiResponse<DoctorPublicProfile>>? = null
    var throwable: Throwable? = null
    var calls: Int = 0

    override suspend fun getDoctorProfile(id: Long): Response<ApiResponse<DoctorPublicProfile>> {
        calls += 1
        throwable?.let { throw it }
        return response ?: error("Response not set in FakeDoctorApi")
    }
}
