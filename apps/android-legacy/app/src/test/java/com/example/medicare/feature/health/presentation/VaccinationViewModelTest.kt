package com.example.medicare.feature.health.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.health.data.remote.VaccinationApi
import com.example.medicare.feature.health.domain.model.AdministerDoseRequest
import com.example.medicare.feature.health.domain.model.CreateVaccinationRequest
import com.example.medicare.feature.health.domain.model.VaccinationRecordResponse
import com.example.medicare.feature.health.domain.model.UpdateScheduledDoseRequest
import kotlinx.coroutines.CompletableDeferred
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class VaccinationViewModelTest {

    @Test
    fun loadVaccinations_consumesAllPagesInStableOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val records = (1L..51L).map { id ->
                VaccinationRecordResponse(
                    id = id,
                    healthProfileId = 1L,
                    vaccineName = "Vaccine $id",
                    totalDoses = 1,
                    doseIntervalDays = null,
                    notes = null,
                    doses = emptyList()
                )
            }
            val api = FakeVaccinationApi().apply {
                recordsForProfile[1L] = records
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            assertEquals(listOf(0, 1), api.vaccinationPageRequests.map { it.second })
            assertEquals((1L..51L).toList(), viewModel.uiState.value.vaccinationGroups.map { it.recordId })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadVaccinations_malformedPageMetadata_failsClosed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeVaccinationApi().apply {
                recordsForProfile[1L] = (1L..51L).map { id ->
                    VaccinationRecordResponse(
                        id = id,
                        healthProfileId = 1L,
                        vaccineName = "Vaccine $id",
                        totalDoses = 1,
                        doseIntervalDays = null,
                        notes = null,
                        doses = emptyList()
                    )
                }
                malformedPagination = true
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            assertEquals("Phản hồi phân trang không hợp lệ", viewModel.uiState.value.error)
            assertTrue(viewModel.uiState.value.vaccinationGroups.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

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
    fun loadVaccinations_whenLoadingNewProfileAndRequestFails_isolatesOldProfileState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val record = VaccinationRecordResponse(
                id = 10L,
                healthProfileId = 1L,
                vaccineName = "BCG",
                totalDoses = 1,
                doseIntervalDays = null,
                notes = null,
                doses = emptyList()
            )
            val api = FakeVaccinationApi()
            api.recordsForProfile[1L] = listOf(record)
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            val state1 = viewModel.uiState.value
            assertEquals(1L, state1.profileId)
            assertEquals(1, state1.vaccinationGroups.size)

            api.getVaccinationsException = IOException("Failed request for profile 2")
            viewModel.loadVaccinations(2L)
            advanceUntilIdle()

            val state2 = viewModel.uiState.value
            assertEquals(2L, state2.profileId)
            assertFalse(state2.isLoading)
            assertEquals("Lỗi kết nối mạng", state2.error)
            assertTrue(state2.vaccinationGroups.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun invalidProfileAndDoseIds_areRejectedWithoutCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeVaccinationApi()
            val viewModel = VaccinationViewModel(api)
            val request = CreateVaccinationRequest(
                vaccineName = "BCG",
                doseNumber = 1,
                status = "PLANNED",
                date = "2026-09-01"
            )

            viewModel.loadVaccinations(0L)
            assertEquals("Hồ sơ sức khỏe không hợp lệ", viewModel.uiState.value.error)
            viewModel.createVaccinationPlan(0L, request) { }
            viewModel.administerDose(0L, AdministerDoseRequest("2026-09-01", "Clinic")) { }
            viewModel.updateScheduledDose(0L, UpdateScheduledDoseRequest("2026-09-01")) { }

            assertEquals(0, api.createVaccinationPlanCallCount)
            assertEquals(0, api.administerDoseCallCount)
            assertEquals(0, api.updateScheduledDoseCallCount)
            assertEquals("Mũi tiêm không hợp lệ", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleAdministerFailure_doesNotOverwriteNewlySelectedProfileState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>()
            val api = FakeVaccinationApi().apply {
                recordsForProfile[2L] = emptyList()
                administerDoseCompletable = completable
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()
            viewModel.administerDose(
                doseId = 10L,
                request = AdministerDoseRequest("2026-09-01", "Clinic")
            ) { }
            testScheduler.runCurrent()
            viewModel.loadVaccinations(2L)
            advanceUntilIdle()

            completable.completeExceptionally(IOException("stale administer failure"))
            advanceUntilIdle()

            assertEquals(2L, viewModel.uiState.value.profileId)
            assertEquals(null, viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isSubmitting)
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

    @Test
    fun loadVaccinations_staleResponseFromOlderRequest_doesNotOverwriteNewerProfileState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val record1 = VaccinationRecordResponse(
                id = 10L,
                healthProfileId = 1L,
                vaccineName = "BCG",
                totalDoses = 1,
                doseIntervalDays = null,
                notes = null,
                doses = emptyList()
            )
            val record2 = VaccinationRecordResponse(
                id = 20L,
                healthProfileId = 2L,
                vaccineName = "HepB",
                totalDoses = 1,
                doseIntervalDays = null,
                notes = null,
                doses = emptyList()
            )
            val api = FakeVaccinationApi()
            api.recordsForProfile[1L] = listOf(record1)
            api.recordsForProfile[2L] = listOf(record2)
            api.profileDelays[1L] = 100L

            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            viewModel.loadVaccinations(2L)

            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(2L, state.profileId)
            assertFalse(state.isLoading)
            assertEquals(1, state.vaccinationGroups.size)
            assertEquals("HepB", state.vaccinationGroups[0].stageLabel)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadVaccinations_filtersInvalidAndCrossProfileRecords() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val valid = VaccinationRecordResponse(
                id = 10L,
                healthProfileId = 1L,
                vaccineName = "BCG",
                totalDoses = 1,
                doseIntervalDays = null,
                notes = null,
                doses = emptyList(),
            )
            val invalidId = valid.copy(id = 0L)
            val crossProfile = valid.copy(id = 20L, healthProfileId = 2L)
            val api = FakeVaccinationApi().apply {
                recordsForProfile[1L] = listOf(invalidId, crossProfile, valid)
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            assertEquals(1L, viewModel.uiState.value.profileId)
            assertEquals(listOf(10L), viewModel.uiState.value.vaccinationGroups.map { it.recordId })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun createVaccinationPlan_updatesExistingEmptyRecordGroupWithoutAppendingDuplicate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val existing = VaccinationRecordResponse(
                id = 30L,
                healthProfileId = 1L,
                vaccineName = "BCG",
                totalDoses = 1,
                doseIntervalDays = null,
                notes = null,
                doses = emptyList()
            )
            val api = FakeVaccinationApi().apply {
                recordsForProfile[1L] = listOf(existing)
                createVaccinationPlanCompletable = CompletableDeferred(
                    Response.success(ApiResponse(true, existing, "ok"))
                )
            }
            val viewModel = VaccinationViewModel(api)
            viewModel.loadVaccinations(1L)
            advanceUntilIdle()

            viewModel.createVaccinationPlan(
                profileId = 1L,
                request = CreateVaccinationRequest(
                    vaccineName = "BCG",
                    doseNumber = 1,
                    status = "PENDING",
                    date = "2026-09-01"
                )
            ) { }
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.vaccinationGroups.size)
            assertEquals(30L, viewModel.uiState.value.vaccinationGroups.single().recordId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun duplicateCreateVaccinationPlan_whilePending_invokesRepositoryOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>()
            val api = FakeVaccinationApi().apply {
                createVaccinationPlanCompletable = completable
            }
            val viewModel = VaccinationViewModel(api)
            val request = CreateVaccinationRequest(
                vaccineName = "BCG",
                doseNumber = 1,
                status = "PLANNED",
                date = "2026-09-01",
            )

            viewModel.createVaccinationPlan(1L, request) { }
            viewModel.createVaccinationPlan(1L, request) { }
            testScheduler.runCurrent()

            assertEquals(1, api.createVaccinationPlanCallCount)
            assertTrue(viewModel.uiState.value.isSubmitting)

            completable.complete(
                Response.success(
                    ApiResponse(true, VaccinationRecordResponse(1L, 1L, "BCG", 1, null, null, emptyList()), "ok")
                )
            )
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSubmitting)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleCreateResponse_doesNotMutateNewlySelectedProfile() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleRecord = VaccinationRecordResponse(40L, 1L, "BCG", 1, null, null, emptyList())
            val currentRecord = VaccinationRecordResponse(50L, 2L, "HepB", 1, null, null, emptyList())
            val completable = CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>()
            val api = FakeVaccinationApi().apply {
                recordsForProfile[2L] = listOf(currentRecord)
                createVaccinationPlanCompletable = completable
            }
            val viewModel = VaccinationViewModel(api)
            var callbackCalled = false

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()
            viewModel.createVaccinationPlan(1L, CreateVaccinationRequest("BCG", 1, "PENDING", "2026-09-01")) {
                callbackCalled = true
            }
            testScheduler.runCurrent()
            viewModel.loadVaccinations(2L)
            advanceUntilIdle()

            completable.complete(Response.success(ApiResponse(true, staleRecord, "ok")))
            advanceUntilIdle()

            assertFalse(callbackCalled)
            assertEquals(2L, viewModel.uiState.value.profileId)
            assertEquals(listOf(50L), viewModel.uiState.value.vaccinationGroups.map { it.recordId })
            assertFalse(viewModel.uiState.value.isSubmitting)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleCreateFailure_doesNotOverwriteNewlySelectedProfileError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>()
            val api = FakeVaccinationApi().apply {
                recordsForProfile[2L] = emptyList()
                createVaccinationPlanCompletable = completable
            }
            val viewModel = VaccinationViewModel(api)

            viewModel.loadVaccinations(1L)
            advanceUntilIdle()
            viewModel.createVaccinationPlan(
                profileId = 1L,
                request = CreateVaccinationRequest("BCG", 1, "PENDING", "2026-09-01")
            ) { }
            testScheduler.runCurrent()

            viewModel.loadVaccinations(2L)
            advanceUntilIdle()
            completable.completeExceptionally(IOException("stale request failed"))
            advanceUntilIdle()

            assertEquals(2L, viewModel.uiState.value.profileId)
            assertFalse(viewModel.uiState.value.isSubmitting)
            assertEquals(null, viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun updateScheduledDose_updatesThroughStableDoseEndpoint() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
        val api = FakeVaccinationApi().apply {
            updateScheduledDoseCompletable = CompletableDeferred(
                Response.success(
                    ApiResponse(
                        true,
                        VaccinationRecordResponse(30L, 1L, "BCG", 1, null, null, emptyList()),
                        "ok"
                    )
                )
            )
        }
        val viewModel = VaccinationViewModel(api)
        var callbackCalled = false

        viewModel.updateScheduledDose(
            doseId = 22L,
            request = UpdateScheduledDoseRequest(scheduledDate = "2026-09-15"),
            onSuccess = { callbackCalled = true }
        )
        advanceUntilIdle()

        assertEquals(1, api.updateScheduledDoseCallCount)
        assertTrue(callbackCalled)
        assertTrue(viewModel.uiState.value.submitSuccess)
        assertFalse(viewModel.uiState.value.isSubmitting)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeVaccinationApi : VaccinationApi {
    var getVaccinationsException: Throwable? = null
    var createVaccinationPlanException: Throwable? = null
    var administerDoseException: Throwable? = null
    var updateScheduledDoseException: Throwable? = null
    var createVaccinationPlanCallCount = 0
    var administerDoseCallCount = 0
    var updateScheduledDoseCallCount = 0
    val recordsForProfile = mutableMapOf<Long, List<VaccinationRecordResponse>>()
    val profileDelays = mutableMapOf<Long, Long>()
    val vaccinationPageRequests = mutableListOf<Pair<Long, Int>>()
    var malformedPagination = false

    var createVaccinationPlanCompletable: CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>? = null
    var administerDoseCompletable: CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>? = null
    var updateScheduledDoseCompletable: CompletableDeferred<Response<ApiResponse<VaccinationRecordResponse>>>? = null

    override suspend fun getVaccinations(profileId: Long): Response<ApiResponse<List<VaccinationRecordResponse>>> {
        getVaccinationsException?.let { throw it }
        profileDelays[profileId]?.let { kotlinx.coroutines.delay(it) }
        val data = recordsForProfile[profileId] ?: emptyList()
        return Response.success(ApiResponse(success = true, data = data, message = "ok"))
    }

    override suspend fun getVaccinationsPage(
        profileId: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<VaccinationRecordResponse>>> {
        getVaccinationsException?.let { throw it }
        profileDelays[profileId]?.let { kotlinx.coroutines.delay(it) }
        val data = recordsForProfile[profileId] ?: emptyList()
        vaccinationPageRequests += profileId to page
        val totalPages = if (data.isEmpty()) 0 else (data.size + size - 1) / size
        val content = data.drop(page * size).take(size)
        val responsePage = if (malformedPagination && page > 0) 0 else page
        return Response.success(
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = content,
                    page = responsePage,
                    size = size,
                    totalElements = data.size.toLong(),
                    totalPages = totalPages,
                    last = if (malformedPagination && page > 0) false else page + 1 >= totalPages
                ),
                message = "ok"
            )
        )
    }

    override suspend fun createVaccinationPlan(
        profileId: Long,
        request: CreateVaccinationRequest
    ): Response<ApiResponse<VaccinationRecordResponse>> {
        createVaccinationPlanException?.let { throw it }
        createVaccinationPlanCallCount++
        createVaccinationPlanCompletable?.let { return it.await() }
        throw UnsupportedOperationException("Not configured")
    }

    override suspend fun administerDose(
        doseId: Long,
        request: AdministerDoseRequest
    ): Response<ApiResponse<VaccinationRecordResponse>> {
        administerDoseException?.let { throw it }
        administerDoseCallCount++
        administerDoseCompletable?.let { return it.await() }
        throw UnsupportedOperationException("Not configured")
    }

    override suspend fun updateScheduledDose(
        doseId: Long,
        request: UpdateScheduledDoseRequest
    ): Response<ApiResponse<VaccinationRecordResponse>> {
        updateScheduledDoseException?.let { throw it }
        updateScheduledDoseCallCount++
        updateScheduledDoseCompletable?.let { return it.await() }
        throw UnsupportedOperationException("Not configured")
    }
}
