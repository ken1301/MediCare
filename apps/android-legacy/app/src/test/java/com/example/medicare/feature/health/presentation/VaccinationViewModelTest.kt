package com.example.medicare.feature.health.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.feature.health.data.remote.VaccinationApi
import com.example.medicare.feature.health.domain.model.AdministerDoseRequest
import com.example.medicare.feature.health.domain.model.CreateVaccinationRequest
import com.example.medicare.feature.health.domain.model.VaccinationRecordResponse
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class VaccinationViewModelTest {

    @Test
    fun loadVaccinations_userMessage_masksIOExceptionWithUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlError = "Failed to connect to http://internal-service:8080/api/v1/health-profiles/1/vaccinations"
            val api = FakeVaccinationApi().apply {
                getVaccinationsException = IOException(urlError)
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.error?.contains("http") == true)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createVaccinationPlan_userMessage_masksIOExceptionWithUrlAndDoesNotCallCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlError = "Failed to connect to http://internal-service:8080/api/v1/health-profiles/1/vaccinations"
            val api = FakeVaccinationApi().apply {
                createVaccinationPlanException = IOException(urlError)
            }
            val viewModel = VaccinationViewModel(api)

            var callbackCalled = false
            val request = CreateVaccinationRequest(
                vaccineName = "BCG",
                doseNumber = 1,
                status = "PLANNED",
                date = "2026-09-01"
            )
            viewModel.createVaccinationPlan(1L, request) {
                callbackCalled = true
            }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSubmitting)
            assertFalse(state.submitSuccess)
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.error?.contains("http") == true)
            assertFalse(callbackCalled)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun administerDose_userMessage_masksIOExceptionWithUrlAndDoesNotCallCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val urlError = "Failed to connect to http://internal-service:8080/api/v1/vaccination-doses/10/administer"
            val api = FakeVaccinationApi().apply {
                administerDoseException = IOException(urlError)
            }
            val viewModel = VaccinationViewModel(api)

            var callbackCalled = false
            val request = AdministerDoseRequest(
                dateAdministered = "2026-08-26",
                location = "Hospital A"
            )
            viewModel.administerDose(10L, request) {
                callbackCalled = true
            }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isSubmitting)
            assertFalse(state.submitSuccess)
            assertEquals("Lỗi kết nối mạng", state.error)
            assertFalse(state.error?.contains("http") == true)
            assertFalse(callbackCalled)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeVaccinationApi : VaccinationApi {
    var getVaccinationsException: Throwable? = null
    var createVaccinationPlanException: Throwable? = null
    var administerDoseException: Throwable? = null

    override suspend fun getVaccinations(profileId: Long): Response<ApiResponse<List<VaccinationRecordResponse>>> {
        getVaccinationsException?.let { throw it }
        return Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))
    }

    override suspend fun createVaccinationPlan(
        profileId: Long,
        request: CreateVaccinationRequest
    ): Response<ApiResponse<VaccinationRecordResponse>> {
        createVaccinationPlanException?.let { throw it }
        throw UnsupportedOperationException("Not configured")
    }

    override suspend fun administerDose(
        doseId: Long,
        request: AdministerDoseRequest
    ): Response<ApiResponse<VaccinationRecordResponse>> {
        administerDoseException?.let { throw it }
        throw UnsupportedOperationException("Not configured")
    }
}
