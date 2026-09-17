package com.example.medicare.feature.medical.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.data.storage.SessionEvent
import com.example.medicare.core.data.storage.SessionGeneration
import com.example.medicare.feature.medical.data.remote.CabinetMedicineResponse
import com.example.medicare.feature.medical.data.remote.CabinetResponse
import com.example.medicare.feature.medical.data.remote.CheckInRequest
import com.example.medicare.feature.medical.data.remote.CreateCabinetMedicineRequest
import com.example.medicare.feature.medical.data.remote.CreateCabinetRequest
import com.example.medicare.feature.medical.data.remote.CreateMedicationScheduleRequest
import com.example.medicare.feature.medical.data.remote.MedicationLogResponse
import com.example.medicare.feature.medical.data.remote.MedicationScheduleResponse
import com.example.medicare.feature.medical.data.remote.MedicineApi
import com.example.medicare.feature.medical.data.remote.PagedMedicationResponse
import com.example.medicare.feature.medical.data.remote.ParseOcrRequest
import com.example.medicare.feature.medical.data.remote.ParsedMedicationDto
import com.example.medicare.feature.medical.data.remote.UpdateCabinetMedicineRequest
import java.io.IOException
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class MedicineViewModelTest {

    @Test
    fun fetchCabinet_consumesAllMedicinePagesInStableOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val medicines = (1L..51L).map { id ->
                CabinetMedicineResponse(id = id, medicineName = "Medicine $id", quantity = id.toDouble())
            }
            val api = FakeMedicineApi().apply {
                getCabinetResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = CabinetResponse(id = 100L, medicines = medicines)
                    )
                )
            }
            val viewModel = MedicineViewModel(
                api,
                createFakeSecureSessionManager(familyId = "10"),
                ioDispatcher = dispatcher
            )
            advanceUntilIdle()

            assertEquals(listOf(0, 1), api.cabinetPageRequests)
            val state = viewModel.cabinetState.value as CabinetState.Success
            assertEquals((1L..51L).toList(), state.medicines.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_sequentialCallsRemainUsableAfterFetchCabinetRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            assertTrue(viewModel.cabinetState.value is CabinetState.Success)
            assertEquals(100L, (viewModel.cabinetState.value as CabinetState.Success).cabinetId)

            var firstSuccess = false
            var firstError: String? = null
            viewModel.addMedicine(
                name = "Paracetamol",
                quantity = 1.0,
                unit = "viên",
                inventoryUnit = null,
                expiryDate = null,
                onSuccess = { firstSuccess = true },
                onError = { firstError = it }
            )
            advanceUntilIdle()

            assertTrue(firstSuccess)
            assertNull(firstError)
            assertEquals(1, api.addMedicineCalls.size)

            var secondSuccess = false
            var secondError: String? = null
            viewModel.addMedicine(
                name = "Ibuprofen",
                quantity = 2.0,
                unit = "viên",
                inventoryUnit = null,
                expiryDate = null,
                onSuccess = { secondSuccess = true },
                onError = { secondError = it }
            )
            advanceUntilIdle()

            assertTrue(secondSuccess)
            assertNull(secondError)
            assertEquals(2, api.addMedicineCalls.size)
            assertEquals("Paracetamol", api.addMedicineCalls[0].medicineName)
            assertEquals("Ibuprofen", api.addMedicineCalls[1].medicineName)
            assertTrue(viewModel.cabinetState.value is CabinetState.Success)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_rejectsStaleCabinetAfterActiveFamilyChanges() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val familyFlow = MutableStateFlow<String?>("10")
            val cabinetRefreshGate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(
                familyId = "10",
                familyIdFlowOverride = familyFlow
            )
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            var error: String? = null
            api.getCabinetGate = cabinetRefreshGate
            familyFlow.value = "20"
            viewModel.addMedicine(
                name = "Paracetamol",
                quantity = 1.0,
                unit = "viên",
                expiryDate = null,
                onError = { error = it }
            )
            testScheduler.runCurrent()

            assertEquals(0, api.addMedicineCalls.size)
            assertEquals("Tủ thuốc đã thay đổi, vui lòng tải lại trước khi thao tác", error)

            cabinetRefreshGate.complete(Unit)
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_forwardsIdempotencyKeyToCabinetRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            viewModel.addMedicine(
                name = "Paracetamol",
                quantity = 1,
                unit = "viên",
                expiryDate = null,
                idempotencyKey = "ocr-batch:item-0"
            )
            advanceUntilIdle()

            assertEquals(listOf("ocr-batch:item-0"), api.addMedicineIdempotencyKeys)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_ignoresDuplicateCallWhileFirstRequestIsInFlight() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi().apply {
                addMedicineGate = gate
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            viewModel.addMedicine(name = "Paracetamol", quantity = 1.0, unit = "viên", expiryDate = null)
            testScheduler.runCurrent()

            assertTrue(viewModel.isActionLoading.value)
            assertEquals(1, api.addMedicineCalls.size)

            viewModel.addMedicine(name = "Paracetamol", quantity = 1.0, unit = "viên", expiryDate = null)
            testScheduler.runCurrent()

            assertEquals(1, api.addMedicineCalls.size)
            gate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun refreshCabinet_failure_preservesLastSuccessfulData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            api.cabinetError = IOException("refresh failed")
            viewModel.fetchCabinet("10")
            advanceUntilIdle()

            val state = viewModel.cabinetState.value as CabinetState.Success
            assertEquals(1, state.medicines.size)
            assertEquals("Initial Medicine", state.medicines.first().medicineName)
            assertEquals("Lỗi kết nối", state.refreshError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchTodaySchedule_filtersInvalidAndCrossProfileLogs() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                todayLogs = listOf(
                    MedicationLogResponse(id = 0L, healthProfileId = 1L, medicineName = "Invalid"),
                    MedicationLogResponse(id = 20L, healthProfileId = 2L, medicineName = "Other profile"),
                    MedicationLogResponse(id = 10L, healthProfileId = 1L, medicineName = "Owned", scheduledTime = "08:00")
                )
            }
            val viewModel = MedicineViewModel(
                api,
                createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L),
                ioDispatcher = dispatcher
            )

            viewModel.fetchTodaySchedule(1L)
            advanceUntilIdle()

            val state = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals(listOf(10L), state.sections.flatMap { it.items }.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun fetchTodaySchedule_ignoresStaleResponseAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstRequestGate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi().apply {
                getTodayLogsLambda = { profileId ->
                    if (profileId == 1L) firstRequestGate.await()
                    Response.success(ApiResponse(success = true, data = listOf(
                        MedicationLogResponse(id = profileId, medicineName = "Profile $profileId", status = "PENDING", scheduledTime = "08:00")
                    )))
                }
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            viewModel.fetchTodaySchedule(1L)
            testScheduler.runCurrent()
            viewModel.fetchTodaySchedule(2L)
            advanceUntilIdle()

            val profileTwoState = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals("Profile 2", profileTwoState.sections.single().items.single().medicineName)

            firstRequestGate.complete(Unit)
            advanceUntilIdle()

            val finalState = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals("Profile 2", finalState.sections.single().items.single().medicineName)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleDose_rejectsInvalidOrUnknownLogWithoutMutatingStateOrCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val checkInCalls = mutableListOf<Long>()
            api.checkInLambda = { logId, _ ->
                checkInCalls += logId
                Response.success(ApiResponse(success = true, data = Unit))
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            viewModel.fetchTodaySchedule(1L)
            advanceUntilIdle()

            viewModel.toggleDose(logId = 0L, currentTaken = false, targetProfileId = 1L)
            viewModel.toggleDose(logId = 999L, currentTaken = false, targetProfileId = 1L)
            advanceUntilIdle()

            val state = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals(0, state.takenCount)
            assertEquals("Lịch thuốc không hợp lệ", viewModel.actionMessage.value)
            assertTrue(checkInCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun toggleDose_failureWithExplicitTargetProfile_callsGetTodayLogsWithTargetProfileId() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                checkInError = IOException("Network check-in failed")
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            viewModel.fetchTodaySchedule(99L)
            advanceUntilIdle()

            val dependentProfileId = 99L
            api.getTodayLogsCalls.clear()

            viewModel.toggleDose(logId = 55L, currentTaken = false, targetProfileId = dependentProfileId)
            advanceUntilIdle()

            assertEquals(1, api.getTodayLogsCalls.size)
            assertEquals(dependentProfileId, api.getTodayLogsCalls.first())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun cabinetMedicineActions_rejectInvalidMedicineIdsWithoutCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            viewModel.updateMedicineQuantity(medicineId = 0L, newQuantity = 1.0)
            viewModel.deleteMedicine(medicineId = -1L)
            advanceUntilIdle()

            assertEquals(0, api.deleteCalls.size)
            assertEquals("Thuốc không hợp lệ", viewModel.actionMessage.value)
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteMedicine_ignoresDuplicateCallWhileInFlight_andResetsLoadingAfterCompletionAndFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi().apply {
                deleteGate = gate
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            viewModel.deleteMedicine(medicineId = 10L)
            testScheduler.runCurrent()

            assertTrue(viewModel.isActionLoading.value)
            assertEquals(1, api.deleteCalls.size)

            viewModel.deleteMedicine(medicineId = 20L)
            testScheduler.runCurrent()

            assertEquals(1, api.deleteCalls.size)
            assertTrue(viewModel.isActionLoading.value)

            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(viewModel.isActionLoading.value)

            api.deleteGate = null
            api.deleteError = IOException("Delete failed")
            viewModel.deleteMedicine(medicineId = 30L)
            advanceUntilIdle()

            assertFalse(viewModel.isActionLoading.value)
            assertEquals(2, api.deleteCalls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun scheduleEntryPoints_rejectInvalidIdsWithoutCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            var createError: String? = null

            viewModel.fetchTodaySchedule(0L)
            viewModel.fetchSchedules(0L)
            viewModel.createSchedule(
                profileId = 0L,
                medicineName = "Paracetamol",
                dosage = "500mg",
                timesPerDay = 1,
                startDate = "2026-09-07",
                endDate = "2026-09-07",
                notes = null,
                onSuccess = {},
                onError = { createError = it }
            )
            viewModel.deleteSchedule(0L, profileId = 1L)
            advanceUntilIdle()

            assertTrue(viewModel.scheduleState.value is ScheduleState.Error)
            assertEquals("Hồ sơ sức khỏe không hợp lệ", createError)
            assertTrue(api.getTodayLogsCalls.isEmpty())
            assertEquals("Lịch thuốc không hợp lệ", viewModel.actionMessage.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchSchedules_filtersInvalidAndCrossProfileRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                getMedicationSchedulesLambda = {
                    Response.success(
                        ApiResponse(
                            success = true,
                            data = PagedMedicationResponse(
                                content = listOf(
                                    MedicationScheduleResponse(id = 0L, healthProfileId = 1L),
                                    MedicationScheduleResponse(id = 20L, healthProfileId = 2L),
                                    MedicationScheduleResponse(id = 10L, healthProfileId = 1L)
                                )
                            )
                        )
                    )
                }
            }
            val viewModel = MedicineViewModel(
                api,
                createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L),
                ioDispatcher = dispatcher
            )

            viewModel.fetchSchedules(1L)
            advanceUntilIdle()

            assertEquals(listOf(10L), viewModel.schedules.value.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun fetchSchedules_ignoresStaleResponseAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi().apply {
                getMedicationSchedulesLambda = { profileId ->
                    if (profileId == 1L) staleGate.await()
                    Response.success(
                        ApiResponse(
                            success = true,
                            data = PagedMedicationResponse(
                                content = listOf(
                                    MedicationScheduleResponse(
                                        id = profileId,
                                        healthProfileId = profileId,
                                        medicineName = "Profile $profileId"
                                    )
                                )
                            ),
                            message = "ok"
                        )
                    )
                }
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            viewModel.fetchSchedules(1L)
            testScheduler.runCurrent()
            viewModel.fetchSchedules(2L)
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.schedules.value.map { it.id })
            staleGate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(2L), viewModel.schedules.value.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun parseScheduledLocalTime_convertsIsoOffsetToSystemDefaultLocalTime_andPreservesUnzonedSemantics() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            val utcInput = "2026-08-29T01:00:00+00:00"
            val expectedUtcConverted = OffsetDateTime.parse(utcInput)
                .atZoneSameInstant(ZoneId.systemDefault())
                .toLocalTime()
            assertEquals(expectedUtcConverted, viewModel.parseScheduledLocalTime(utcInput))

            val businessInput = "2026-08-29T08:00:00+07:00"
            val expectedBusinessConverted = OffsetDateTime.parse(businessInput)
                .atZoneSameInstant(ZoneId.systemDefault())
                .toLocalTime()
            assertEquals(expectedBusinessConverted, viewModel.parseScheduledLocalTime(businessInput))

            val businessZoneExplicit = ZoneId.of("Asia/Ho_Chi_Minh")
            val expectedBusinessZoneTime = OffsetDateTime.parse(utcInput)
                .atZoneSameInstant(businessZoneExplicit)
                .toLocalTime()
            assertEquals(LocalTime.of(8, 0), expectedBusinessZoneTime)

            val unzonedInput = "2026-08-29T08:00:00"
            assertEquals(LocalTime.of(8, 0), viewModel.parseScheduledLocalTime(unzonedInput))

            val timeOnlyInput = "08:00"
            assertEquals(LocalTime.of(8, 0), viewModel.parseScheduledLocalTime(timeOnlyInput))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleDose_consecutiveSuccessfulToggles_preservesBothUpdates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                todayLogs = listOf(
                    MedicationLogResponse(id = 55L, medicineName = "Med 1", status = "PENDING", scheduledTime = "08:00"),
                    MedicationLogResponse(id = 56L, medicineName = "Med 2", status = "PENDING", scheduledTime = "09:00")
                )
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            viewModel.fetchTodaySchedule(1L)
            advanceUntilIdle()

            val initialSuccess = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals(0, initialSuccess.takenCount)

            viewModel.toggleDose(logId = 55L, currentTaken = false, targetProfileId = 1L)
            viewModel.toggleDose(logId = 56L, currentTaken = false, targetProfileId = 1L)
            advanceUntilIdle()

            val finalState = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals(2, finalState.takenCount)
            val logs = finalState.sections.flatMap { it.items }
            assertEquals("TAKEN", logs.first { it.id == 55L }.status)
            assertEquals("TAKEN", logs.first { it.id == 56L }.status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleDose_consecutiveToggles_serializedAndNoStaleStateOnFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                todayLogs = listOf(
                    MedicationLogResponse(id = 55L, medicineName = "Med 1", status = "PENDING", scheduledTime = "08:00"),
                    MedicationLogResponse(id = 56L, medicineName = "Med 2", status = "PENDING", scheduledTime = "09:00")
                )
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10", activeProfileId = 1L)
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            viewModel.fetchTodaySchedule(1L)
            advanceUntilIdle()

            val firstCheckInGate = CompletableDeferred<Unit>()
            var firstCheckInAttempted = false

            api.checkInLambda = { logId, _ ->
                if (logId == 55L) {
                    firstCheckInAttempted = true
                    firstCheckInGate.await()
                    throw IOException("Network failure on 55")
                } else {
                    Response.success(ApiResponse(success = true, data = Unit))
                }
            }

            viewModel.toggleDose(logId = 55L, currentTaken = false, targetProfileId = 1L)
            testScheduler.runCurrent()

            assertTrue(firstCheckInAttempted)

            viewModel.toggleDose(logId = 56L, currentTaken = false, targetProfileId = 1L)
            testScheduler.runCurrent()

            firstCheckInGate.complete(Unit)
            advanceUntilIdle()

            val finalState = viewModel.scheduleState.value as ScheduleState.Success
            assertEquals(1, finalState.takenCount)
            val logs = finalState.sections.flatMap { it.items }
            assertEquals("PENDING", logs.first { it.id == 55L }.status)
            assertEquals("TAKEN", logs.first { it.id == 56L }.status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_withNotes_normalizesBlankAndPopulatesRequestNotes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            var successWithNotes = false
            viewModel.addMedicine(
                name = "Aspirin",
                quantity = 1,
                unit = "viên",
                expiryDate = null,
                notes = "Uống sau khi ăn",
                onSuccess = { successWithNotes = true }
            )
            advanceUntilIdle()

            assertTrue(successWithNotes)
            assertEquals(1, api.addMedicineCalls.size)
            assertEquals("Uống sau khi ăn", api.addMedicineCalls.last().notes)

            var successWithBlankNotes = false
            viewModel.addMedicine(
                name = "Vitamin C",
                quantity = 2.0,
                unit = "viên",
                inventoryUnit = null,
                expiryDate = null,
                notes = "   ",
                onSuccess = { successWithBlankNotes = true }
            )
            advanceUntilIdle()

            assertTrue(successWithBlankNotes)
            assertEquals(2, api.addMedicineCalls.size)
            assertNull(api.addMedicineCalls.last().notes)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addMedicine_completionCallback_canStartNextRequest_forOcrBatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            var completed = 0
            lateinit var saveNext: (Int) -> Unit
            saveNext = { index ->
                if (index < 2) {
                    viewModel.addMedicine(
                        name = "OCR medicine $index",
                        quantity = 1,
                        unit = "viên",
                        expiryDate = null,
                        onSuccess = {
                            completed++
                            saveNext(index + 1)
                        }
                    )
                }
            }

            saveNext(0)
            advanceUntilIdle()

            assertEquals(2, api.addMedicineCalls.size)
            assertEquals(2, completed)
            assertFalse(viewModel.isActionLoading.value)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun mergeOcrMedicationNotes_preservesDosageAndOriginalNotes() {
        assertEquals("1 vien / 8 gio\nUong sau an", mergeOcrMedicationNotes("1 vien / 8 gio", "Uong sau an"))
        assertEquals("Uong sau an", mergeOcrMedicationNotes(null, "Uong sau an"))
        assertEquals(null, mergeOcrMedicationNotes(" ", null))
    }
    @Test
    fun ocrSaveStatusSaver_recoversInterruptedRows_andNormalizesBatchSize() {
        val saverScope = object : androidx.compose.runtime.saveable.SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }

        val saved = with(OcrSaveStatusListSaver) {
            saverScope.save(listOf(0, 1, 2, 3))
        }
        val restored = OcrSaveStatusListSaver.restore(saved!!)

        assertEquals(listOf(0, 3, 2, 3), restored)
        assertEquals(listOf(0, 3, 2), normalizeOcrSaveStatuses(restored!!, 3))
        assertEquals(listOf(0, 3, 2, 3, 0), normalizeOcrSaveStatuses(restored, 5))
    }
    @Test
    fun parsedMedicationListSaver_and_normalizeOcrStepState_preserveDataAndEnforceContract() {
        val originalList = listOf(
            ParsedMedicationDto(
                medicineName = "Paracetamol 500mg",
                totalQuantity = 10,
                unit = "viên",
                dosage = "1 viên / 8 giờ",
                frequency = "3 lần / ngày",
                notes = "Uống sau ăn"
            )
        )

        val saverScope = object : androidx.compose.runtime.saveable.SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }

        val saved = with(ParsedMedicationListSaver) { saverScope.save(originalList) }
        val restored = ParsedMedicationListSaver.restore(saved!!)

        org.junit.Assert.assertNotNull(restored)
        assertEquals(originalList.size, restored!!.size)
        assertEquals(originalList.first().medicineName, restored.first().medicineName)
        assertEquals(originalList.first().dosage, restored.first().dosage)
        assertEquals(originalList.first().notes, restored.first().notes)

        assertEquals(0, normalizeOcrStepState(step = 1, parsedMedications = emptyList()))
        assertEquals(1, normalizeOcrStepState(step = 1, parsedMedications = originalList))
        assertEquals(0, normalizeOcrStepState(step = 0, parsedMedications = emptyList()))
    }

    @Test
    fun parseOcrText_withConsent_callsApiAndDeliversResult() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi().apply {
                parseOcrResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = listOf(ParsedMedicationDto(medicineName = "Paracetamol 500mg"))
                    )
                )
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            var result: List<ParsedMedicationDto>? = null
            var error: String? = null

            viewModel.parseOcrText(
                rawText = "Paracetamol 500mg",
                consentGiven = true,
                onSuccess = { result = it },
                onError = { error = it }
            )
            advanceUntilIdle()

            assertEquals(1, api.parseOcrCalls.size)
            assertTrue(api.parseOcrCalls.first().consentGiven)
            assertEquals("Paracetamol 500mg", api.parseOcrCalls.first().rawText)
            org.junit.Assert.assertNotNull(result)
            assertEquals(1, result?.size)
            assertNull(error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun parseOcrText_rejectsBlankTextWithoutApiCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            var error: String? = null
            viewModel.parseOcrText(
                rawText = "   ",
                consentGiven = true,
                onSuccess = {},
                onError = { error = it }
            )
            advanceUntilIdle()

            assertEquals(0, api.parseOcrCalls.size)
            assertEquals("Nội dung OCR không được để trống", error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun parseOcrText_ignoresDuplicateCallWhileFirstRequestIsInFlight_andAllowsRetryAfterCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<Unit>()
            val api = FakeMedicineApi().apply {
                parseOcrGate = gate
            }
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)
            advanceUntilIdle()

            var duplicateError: String? = null
            viewModel.parseOcrText("Paracetamol 500mg", true, {}, {})
            testScheduler.runCurrent()
            assertEquals(1, api.parseOcrCalls.size)
            assertTrue(viewModel.isActionLoading.value)

            viewModel.parseOcrText(
                rawText = "Paracetamol 500mg",
                consentGiven = true,
                onSuccess = {},
                onError = { duplicateError = it }
            )
            assertEquals(1, api.parseOcrCalls.size)
            assertEquals("Yêu cầu phân tích OCR khác đang được xử lý", duplicateError)

            gate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.isActionLoading.value)

            api.parseOcrGate = null
            viewModel.parseOcrText("Paracetamol 500mg", true, {}, {})
            advanceUntilIdle()
            assertEquals(2, api.parseOcrCalls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun parseOcrText_withoutConsent_refusesApiCallAndReturnsError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeMedicineApi()
            val sessionManager = createFakeSecureSessionManager(familyId = "10")
            val viewModel = MedicineViewModel(api, sessionManager, ioDispatcher = dispatcher)

            var result: List<ParsedMedicationDto>? = null
            var error: String? = null

            viewModel.parseOcrText(
                rawText = "Paracetamol 500mg",
                consentGiven = false,
                onSuccess = { result = it },
                onError = { error = it }
            )
            advanceUntilIdle()

            assertEquals(0, api.parseOcrCalls.size)
            assertNull(result)
            org.junit.Assert.assertNotNull(error)
            assertTrue(error!!.contains("đồng ý"))
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeMedicineApi : MedicineApi {
    var cabinetError: Throwable? = null
    var getCabinetGate: CompletableDeferred<Unit>? = null
    var getCabinetResponse: Response<ApiResponse<CabinetResponse>> = Response.success(
        ApiResponse(
            success = true,
            data = CabinetResponse(
                id = 100L,
                medicines = listOf(
                    CabinetMedicineResponse(id = 1L, medicineName = "Initial Medicine", quantity = 10.0)
                )
            )
        )
    )
    val cabinetPageRequests = mutableListOf<Int>()
    val addMedicineCalls = mutableListOf<CreateCabinetMedicineRequest>()
    val addMedicineIdempotencyKeys = mutableListOf<String?>()
    var addMedicineGate: CompletableDeferred<Unit>? = null
    var addMedicineResponse: Response<ApiResponse<CabinetMedicineResponse>> = Response.success(
        ApiResponse(
            success = true,
            data = CabinetMedicineResponse(id = 2L, medicineName = "Added Medicine", quantity = 5.0)
        )
    )

    var deleteGate: CompletableDeferred<Unit>? = null
    val deleteCalls = mutableListOf<Pair<Long, Long>>()
    var deleteResponse: Response<ApiResponse<Unit>> = Response.success(
        ApiResponse(success = true, data = Unit)
    )
    var deleteError: Throwable? = null

    val getTodayLogsCalls = mutableListOf<Long>()
    var getMedicationSchedulesLambda: (suspend (Long) -> Response<ApiResponse<PagedMedicationResponse>>)? = null
    var checkInError: Throwable? = null
    var checkInResponse: Response<ApiResponse<Unit>> = Response.success(
        ApiResponse(success = true, data = Unit)
    )
    var todayLogs: List<MedicationLogResponse> = listOf(
        MedicationLogResponse(id = 55L, medicineName = "Med", status = "PENDING", scheduledTime = "08:00")
    )
    var checkInLambda: (suspend (Long, CheckInRequest) -> Response<ApiResponse<Unit>>)? = null
    var getTodayLogsLambda: (suspend (Long) -> Response<ApiResponse<List<MedicationLogResponse>>>)? = null

    val parseOcrCalls = mutableListOf<ParseOcrRequest>()
    var parseOcrGate: CompletableDeferred<Unit>? = null
    var parseOcrResponse: Response<ApiResponse<List<ParsedMedicationDto>>> = Response.success(
        ApiResponse(success = true, data = emptyList())
    )

    override suspend fun getCabinet(familyId: String): Response<ApiResponse<CabinetResponse>> {
        getCabinetGate?.await()
        cabinetError?.let { throw it }
        return getCabinetResponse
    }

    override suspend fun getCabinetMedicinesPage(
        cabinetId: Long,
        status: String,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<CabinetMedicineResponse>>> {
        cabinetPageRequests += page
        val medicines = getCabinetResponse.body()?.data?.medicines.orEmpty()
        val totalPages = if (medicines.isEmpty()) 0 else (medicines.size + size - 1) / size
        return Response.success(
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = medicines.drop(page * size).take(size),
                    page = page,
                    size = size,
                    totalElements = medicines.size.toLong(),
                    totalPages = totalPages,
                    last = page + 1 >= totalPages
                )
            )
        )
    }

    override suspend fun addMedicineToCabinet(
        cabinetId: Long,
        request: CreateCabinetMedicineRequest,
        idempotencyKey: String?
    ): Response<ApiResponse<CabinetMedicineResponse>> {
        addMedicineCalls.add(request)
        addMedicineIdempotencyKeys.add(idempotencyKey)
        addMedicineGate?.await()
        return addMedicineResponse
    }

    override suspend fun updateCabinetMedicine(
        cabinetId: Long,
        medicineId: Long,
        request: UpdateCabinetMedicineRequest
    ): Response<ApiResponse<CabinetMedicineResponse>> = TODO("Not implemented")

    override suspend fun deleteCabinetMedicine(
        cabinetId: Long,
        medicineId: Long
    ): Response<ApiResponse<Unit>> {
        deleteCalls.add(Pair(cabinetId, medicineId))
        deleteGate?.await()
        deleteError?.let { throw it }
        return deleteResponse
    }

    override suspend fun createCabinet(request: CreateCabinetRequest): Response<ApiResponse<CabinetResponse>> = TODO("Not implemented")

    override suspend fun getTodayLogs(profileId: Long): Response<ApiResponse<List<MedicationLogResponse>>> {
        getTodayLogsCalls.add(profileId)
        getTodayLogsLambda?.let { return it(profileId) }
        return Response.success(ApiResponse(success = true, data = todayLogs))
    }

    override suspend fun checkInDose(logId: Long, request: CheckInRequest): Response<ApiResponse<Unit>> {
        checkInLambda?.let { return it(logId, request) }
        checkInError?.let { throw it }
        return checkInResponse
    }

    override suspend fun getMedicationSchedules(
        profileId: Long,
        page: Int,
        size: Int,
        sort: String
    ): Response<ApiResponse<PagedMedicationResponse>> = getMedicationSchedulesLambda?.invoke(profileId)
        ?: Response.success(ApiResponse(success = true, data = PagedMedicationResponse(), message = "ok"))

    override suspend fun createMedicationSchedule(
        profileId: Long,
        request: CreateMedicationScheduleRequest
    ): Response<ApiResponse<MedicationScheduleResponse>> = TODO("Not implemented")

    override suspend fun deleteMedicationSchedule(scheduleId: Long): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun completeMedicationSchedule(scheduleId: Long): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun parseOcrText(request: ParseOcrRequest, idempotencyKey: String?): Response<ApiResponse<List<ParsedMedicationDto>>> {
        parseOcrCalls.add(request)
        parseOcrGate?.await()
        return parseOcrResponse
    }
}

private fun createFakeSecureSessionManager(
    familyId: String? = "10",
    activeProfileId: Long? = 1L,
    familyIdFlowOverride: MutableStateFlow<String?>? = null
): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    val sessionManager = unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager

    val storage = mutableMapOf<String, Any?>()
    if (familyId != null) storage["x_family_id"] = familyId
    if (activeProfileId != null) storage["active_profile_id"] = activeProfileId

    val fakeEditor = java.lang.reflect.Proxy.newProxyInstance(
        android.content.SharedPreferences.Editor::class.java.classLoader,
        arrayOf(android.content.SharedPreferences.Editor::class.java)
    ) { proxy, method, args ->
        when (method?.name) {
            "putString", "putLong", "putBoolean", "putInt", "putFloat", "putStringSet" -> {
                if (args != null && args.size >= 2 && args[0] is String) {
                    storage[args[0] as String] = args[1]
                }
                proxy
            }
            "remove" -> {
                if (args != null && args.size >= 1 && args[0] is String) {
                    storage.remove(args[0] as String)
                }
                proxy
            }
            "clear" -> {
                storage.clear()
                proxy
            }
            "apply", "commit" -> null
            else -> proxy
        }
    } as android.content.SharedPreferences.Editor

    val fakePrefs = java.lang.reflect.Proxy.newProxyInstance(
        android.content.SharedPreferences::class.java.classLoader,
        arrayOf(android.content.SharedPreferences::class.java)
    ) { _, method, args ->
        when (method?.name) {
            "getString" -> storage[args[0] as String] as? String ?: args[1]
            "getLong" -> storage[args[0] as String] as? Long ?: args[1]
            "getBoolean" -> storage[args[0] as String] as? Boolean ?: args[1]
            "getInt" -> storage[args[0] as String] as? Int ?: args[1]
            "getFloat" -> storage[args[0] as String] as? Float ?: args[1]
            "getStringSet" -> storage[args[0] as String] as? Set<String> ?: args[1]
            "contains" -> storage.containsKey(args[0] as String)
            "edit" -> fakeEditor
            else -> null
        }
    } as android.content.SharedPreferences

    fun setField(name: String, value: Any?) {
        val field = SecureSessionManager::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(sessionManager, value)
    }

    val familyFlow = familyIdFlowOverride ?: MutableStateFlow(familyId)
    val activeProfileFlow = MutableStateFlow(activeProfileId)
    val tokenFlow = MutableStateFlow<String?>(null)
    val refreshTokenFlow = MutableStateFlow<String?>(null)
    val sessionEvents = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1)
    val userRoleFlow = MutableStateFlow<String?>(null)
    val userEmailFlow = MutableStateFlow<String?>(null)
    val userNameFlow = MutableStateFlow<String?>(null)
    val userAvatarFlow = MutableStateFlow<String?>(null)

    setField("encryptedPrefs", fakePrefs)
    setField("sessionGeneration", SessionGeneration())
    setField("_tokenFlow", tokenFlow)
    setField("tokenFlow", tokenFlow)
    setField("_refreshTokenFlow", refreshTokenFlow)
    setField("refreshTokenFlow", refreshTokenFlow)
    setField("_sessionEvents", sessionEvents)
    setField("sessionEvents", sessionEvents)
    setField("_familyIdFlow", familyFlow)
    setField("familyIdFlow", familyFlow)
    setField("_activeProfileIdFlow", activeProfileFlow)
    setField("activeProfileIdFlow", activeProfileFlow)
    setField("_userRoleFlow", userRoleFlow)
    setField("userRoleFlow", userRoleFlow)
    setField("_userEmailFlow", userEmailFlow)
    setField("userEmailFlow", userEmailFlow)
    setField("_userNameFlow", userNameFlow)
    setField("userNameFlow", userNameFlow)
    setField("_userAvatarFlow", userAvatarFlow)
    setField("userAvatarFlow", userAvatarFlow)

    return sessionManager
}
