package com.example.medicare.feature.profile.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.health.data.remote.GrowthApi
import com.example.medicare.feature.health.domain.model.GrowthChartPointResponse
import com.example.medicare.feature.health.domain.model.GrowthRecordCreateRequest
import com.example.medicare.feature.health.domain.model.GrowthRecordResponse
import com.example.medicare.feature.profile.domain.port.MedicalProfileDataSource
import com.example.medicare.model.HealthProfile
import com.example.medicare.model.MedicalCondition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class UserMedicalViewModelTest {

    @Test
    fun loadGrowthData_consumesAllRecordAndChartPagesInOrder() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val records = (1L..51L).map { id -> record().copy(id = id) }
            val chart = (0L..100L).map { offset ->
                chartPoint().copy(
                    recordDate = LocalDate.of(2020, 1, 1).plusDays(offset).toString()
                )
            }
            val growthApi = FakeGrowthApi().apply {
                recordsResponse = Response.success(ApiResponse(success = true, data = records, message = "ok"))
                chartResponse = Response.success(ApiResponse(success = true, data = chart, message = "ok"))
            }
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(), growthApi)

            viewModel.loadGrowthData(10L)
            advanceUntilIdle()

            assertEquals(listOf(0, 1), growthApi.growthRecordPageRequests)
            assertEquals(listOf(0, 1), growthApi.growthChartPageRequests)
            assertEquals(records, viewModel.uiState.value.growthRecords)
            assertEquals(chart, viewModel.uiState.value.growthChart)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private val businessZone = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test
    fun invalidProfileId_failsClosedWithoutRepositoryOrApiCalls() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource()
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.loadProfile(profileId = 0L)
            viewModel.loadGrowthData(profileId = -1L)
            viewModel.saveGrowthRecord(profileId = 0L)
            viewModel.saveMedicalProfile(profileId = -1L)
            advanceUntilIdle()

            assertEquals(0, repository.getFamilyProfileCalls)
            assertEquals(0, repository.updateProfileCalls)
            assertEquals(0, growthApi.getGrowthRecordsCalls)
            assertEquals(0, growthApi.getGrowthChartCalls)
            assertEquals(0, growthApi.addGrowthCalls)
            assertEquals("Hồ sơ sức khỏe không hợp lệ", viewModel.uiState.value.profileLoadError)
            assertEquals("Hồ sơ sức khỏe không hợp lệ", viewModel.uiState.value.error)
            assertEquals("Hồ sơ sức khỏe không hợp lệ", viewModel.uiState.value.growthError)
            assertTrue(!viewModel.uiState.value.isLoading)
            assertTrue(!viewModel.uiState.value.isGrowthLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_rejectsFutureDateBeforeCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource()
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.onGrowthRecordDateChange(LocalDate.now(businessZone).plusDays(1).toString())
            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")
            viewModel.saveGrowthRecord(profileId = 10L)
            advanceUntilIdle()

            assertEquals("Ngày ghi nhận không được ở tương lai", viewModel.uiState.value.growthError)
            assertEquals(0, growthApi.addGrowthCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_rejectsDateBeforeProfileBirthDateBeforeCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.onGrowthRecordDateChange("2022-06-17")
            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")
            viewModel.saveGrowthRecord(profileId = 10L)
            advanceUntilIdle()

            assertEquals("Ngày ghi nhận không được trước ngày sinh", viewModel.uiState.value.growthError)
            assertEquals(0, growthApi.addGrowthCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_rejectsBackendIncompatiblePrecisionBeforeCallingApi() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.onGrowthWeightChange("12.345")
            viewModel.onGrowthHeightChange("85")
            viewModel.saveGrowthRecord(profileId = 10L)
            advanceUntilIdle()

            assertEquals("Cân nặng chỉ được tối đa 2 chữ số thập phân", viewModel.uiState.value.growthError)
            assertEquals(0, growthApi.addGrowthCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_clearsDraftAndReloadsOnSuccess() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val growthApi = FakeGrowthApi().apply {
                addGrowthResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = GrowthRecordResponse(
                            id = 1L,
                            recordDate = LocalDate.now(businessZone).toString(),
                            weightKg = 12.5,
                            heightCm = 85.0
                        ),
                        message = "ok"
                    )
                )
                recordsResponse = Response.success(ApiResponse(success = true, data = listOf(record()), message = "ok"))
                chartResponse = Response.success(ApiResponse(success = true, data = listOf(chartPoint()), message = "ok"))
            }
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")
            viewModel.onGrowthHeadCircumferenceChange("45")
            viewModel.onGrowthNotesChange("Ổn định")
            viewModel.saveGrowthRecord(profileId = 10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.growthWeight)
            assertEquals("", state.growthHeight)
            assertEquals("", state.growthHeadCircumference)
            assertEquals("", state.growthNotes)
            assertEquals("Đã lưu chỉ số tăng trưởng", state.successMessage)
            assertEquals(1, state.growthRecords.size)
            assertEquals(1, growthApi.addGrowthCalls)
            assertEquals(1, repository.getFamilyProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_acceptsBusinessTodayWhenJvmIsUtc() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val originalTimeZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val growthApi = FakeGrowthApi().apply {
                addGrowthResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = GrowthRecordResponse(
                            id = 2L,
                            recordDate = LocalDate.now(businessZone).toString(),
                            weightKg = 12.5,
                            heightCm = 85.0
                        ),
                        message = "ok"
                    )
                )
            }
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.onGrowthRecordDateChange(LocalDate.now(businessZone).toString())
            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")
            viewModel.saveGrowthRecord(profileId = 10L)
            advanceUntilIdle()

            assertEquals(1, growthApi.addGrowthCalls)
            assertNull(viewModel.uiState.value.growthError)
        } finally {
            TimeZone.setDefault(originalTimeZone)
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_requiresRequiredFields() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource()
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.saveMedicalProfile(profileId = 10L)
            advanceUntilIdle()

            assertEquals("Vui lòng nhập đầy đủ họ tên, ngày sinh và giới tính", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_rejectsOversizedNameBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())
            viewModel.loadProfile(10L)
            advanceUntilIdle()

            viewModel.onFullNameChange("x".repeat(101))
            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals("Họ và tên không được vượt quá 100 ký tự", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_rejectsInvalidEmergencyPhoneBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())
            viewModel.loadProfile(10L)
            advanceUntilIdle()

            viewModel.onEmergencyPhoneChange("not-a-phone")
            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals("Số điện thoại liên hệ khẩn cấp không đúng định dạng", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_rejectsOutOfRangeHeightBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())
            viewModel.loadProfile(10L)
            advanceUntilIdle()

            viewModel.onHeightChange("29")
            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals("Chiều cao phải trong khoảng 30 - 250 cm", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_exposesRetryableProfileLoadErrorWithoutFakeProfileData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource()
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            assertEquals("profile not configured", viewModel.uiState.value.profileLoadError)
            assertNull(viewModel.uiState.value.profileData)
            assertEquals(1, repository.getFamilyProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_updatesSuccessStateWhenRepositorySucceeds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val growthApi = FakeGrowthApi()
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.saveMedicalProfile(profileId = 10L)
            advanceUntilIdle()

            assertEquals(1, repository.updateProfileCalls)
            assertEquals("Cập nhật hồ sơ sức khỏe thành công.", viewModel.uiState.value.successMessage)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_masksIOExceptionUrlAndDoesNotExposeHealthData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sensitiveUrl = "https://api.medicare.com/health/profile/10?diag=sensitive_condition"
            val repository = FakeMedicalProfileDataSource(
                getProfileResult = Result.failure(IOException("Failed to connect to $sensitiveUrl"))
            )
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Không thể tải hồ sơ sức khỏe", state.profileLoadError)
            assertEquals("Không thể tải hồ sơ sức khỏe", state.error)
            assertTrue(state.profileLoadError?.contains("https://") == false)
            assertTrue(state.profileLoadError?.contains("sensitive_condition") == false)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadGrowthData_masksIOExceptionUrlAndDoesNotExposeHealthData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sensitiveUrl = "https://api.medicare.com/health/growth/10?history=asthma"
            val growthApi = FakeGrowthApi().apply {
                getGrowthRecordsError = IOException("Connection timeout to $sensitiveUrl")
            }
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(), growthApi)

            viewModel.loadGrowthData(10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi kết nối khi tải dữ liệu tăng trưởng", state.growthError)
            assertTrue(state.growthError?.contains("https://") == false)
            assertTrue(state.growthError?.contains("asthma") == false)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadGrowthData_surfacesChartErrorMessageWhenRecordsSucceedsAndChartFails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val growthApi = FakeGrowthApi().apply {
                recordsResponse = Response.success(ApiResponse(success = true, data = listOf(record()), message = "ok"))
                chartResponse = Response.error(
                    500,
                    """{"message":"Lỗi tải biểu đồ"}""".toResponseBody("application/json".toMediaType())
                )
            }
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(), growthApi)

            viewModel.loadGrowthData(10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi tải biểu đồ", state.growthError)
            assertEquals(false, state.isGrowthLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_masksIOExceptionUrlAndDoesNotExposeHealthData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sensitiveUrl = "https://api.medicare.com/health/growth/10?weight=12.5"
            val growthApi = FakeGrowthApi().apply {
                addGrowthError = IOException("Failed POST $sensitiveUrl")
            }
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(), growthApi)

            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")
            viewModel.saveGrowthRecord(10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Lỗi kết nối khi lưu chỉ số tăng trưởng", state.growthError)
            assertTrue(state.growthError?.contains("https://") == false)
            assertTrue(state.growthError?.contains("12.5") == false)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_masksIOExceptionUrlAndDoesNotExposeHealthData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sensitiveUrl = "https://api.medicare.com/health/profile/10?allergy=peanuts"
            val repository = FakeMedicalProfileDataSource(
                profile = profile(),
                updateResult = Result.failure(IOException("Failed PUT $sensitiveUrl"))
            )
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Cap nhat that bai", state.error)
            assertTrue(state.error?.contains("https://") == false)
            assertTrue(state.error?.contains("peanuts") == false)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onBirthdayChange_and_onGenderChange_updateUiState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(), FakeGrowthApi())

            viewModel.onBirthdayChange("2000-01-15")
            viewModel.onGenderChange("MALE")

            val state = viewModel.uiState.value
            assertEquals("2000-01-15", state.birthday)
            assertEquals("MALE", state.gender)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_succeedsAfterPopulatingMissingBirthdayAndGender() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val incompleteProfile = profile().copy(dateOfBirth = null, gender = null)
            val repository = FakeMedicalProfileDataSource(profile = incompleteProfile)
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.birthday)
            assertNull(viewModel.uiState.value.gender)

            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()
            assertEquals("Vui lòng nhập đầy đủ họ tên, ngày sinh và giới tính", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)

            viewModel.onBirthdayChange("2020-05-10")
            viewModel.onGenderChange("FEMALE")

            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals(1, repository.updateProfileCalls)
            assertEquals("Cập nhật hồ sơ sức khỏe thành công.", viewModel.uiState.value.successMessage)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_rejectsFutureBirthdayDate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            val futureDate = LocalDate.now(businessZone).plusDays(1).toString()
            viewModel.onBirthdayChange(futureDate)

            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals("Ngày sinh không được nằm trong tương lai", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_rejectsMalformedBirthdayDate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.onBirthdayChange("2020-02-31")

            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals("Ngày sinh không hợp lệ", viewModel.uiState.value.error)
            assertEquals(0, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_duplicateCallsInvokeUpdateProfileOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            viewModel.saveMedicalProfile(10L)
            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()

            assertEquals(1, repository.updateProfileCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveGrowthRecord_duplicateCallsInvokeAddGrowthRecordOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val growthApi = FakeGrowthApi().apply {
                addGrowthResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = GrowthRecordResponse(
                            id = 1L,
                            recordDate = LocalDate.now(businessZone).toString(),
                            weightKg = 12.5,
                            heightCm = 85.0
                        ),
                        message = "ok"
                    )
                )
            }
            val viewModel = UserMedicalViewModel(FakeMedicalProfileDataSource(profile = profile()), growthApi)

            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85")

            viewModel.saveGrowthRecord(10L)
            viewModel.saveGrowthRecord(10L)
            advanceUntilIdle()

            assertEquals(1, growthApi.addGrowthCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_switchingProfileClearsGrowthDrafts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            viewModel.onGrowthWeightChange("12.5")
            viewModel.onGrowthHeightChange("85.0")
            viewModel.onGrowthHeadCircumferenceChange("45.0")
            viewModel.onGrowthNotesChange("Ghi chú")

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            assertEquals("12.5", viewModel.uiState.value.growthWeight)
            assertEquals("85.0", viewModel.uiState.value.growthHeight)

            viewModel.loadProfile(20L)
            advanceUntilIdle()
            assertEquals("", viewModel.uiState.value.growthWeight)
            assertEquals("", viewModel.uiState.value.growthHeight)
            assertEquals("", viewModel.uiState.value.growthHeadCircumference)
            assertEquals("", viewModel.uiState.value.growthNotes)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_refreshDoesNotEnterFullScreenLoadingMode() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeMedicalProfileDataSource(profile = profile())
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()

            val loadingStatesDuringSave = mutableListOf<Boolean>()
            val collectorJob = launch {
                viewModel.uiState.collect { state ->
                    loadingStatesDuringSave.add(state.isLoading)
                }
            }

            viewModel.saveMedicalProfile(10L)
            advanceUntilIdle()
            collectorJob.cancel()

            assertTrue(loadingStatesDuringSave.all { !it })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadProfile_ignoresStaleResponseAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstProfile = profile().copy(id = 10L, name = "Hồ sơ A")
            val secondProfile = profile().copy(id = 20L, name = "Hồ sơ B")
            val firstResponse = CompletableDeferred<Result<HealthProfile>>()
            val repository = FakeMedicalProfileDataSource().apply {
                getProfileHandler = { profileId ->
                    if (profileId == 10L) firstResponse.await()
                    else Result.success(secondProfile)
                }
            }
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            runCurrent()
            viewModel.loadProfile(20L)
            advanceUntilIdle()

            assertEquals("Hồ sơ B", viewModel.uiState.value.profileData?.name)

            firstResponse.complete(Result.success(firstProfile))
            advanceUntilIdle()

            assertEquals("Hồ sơ B", viewModel.uiState.value.profileData?.name)
            assertEquals("Hồ sơ B", viewModel.uiState.value.fullName)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadGrowthData_ignoresStaleResponseAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstRecordsResponse = CompletableDeferred<Response<ApiResponse<List<GrowthRecordResponse>>>>()
            val growthApi = FakeGrowthApi().apply {
                getGrowthRecordsHandler = { profileId ->
                    if (profileId == 10L) firstRecordsResponse.await()
                    else Response.success(ApiResponse(success = true, data = listOf(record())))
                }
                chartResponse = Response.success(ApiResponse(success = true, data = listOf(chartPoint())))
            }
            val repository = FakeMedicalProfileDataSource(
                profile = profile().copy(id = 10L, name = "Hồ sơ A")
            )
            val viewModel = UserMedicalViewModel(repository, growthApi)

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.loadGrowthData(10L)
            runCurrent()

            viewModel.loadProfile(20L)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.growthRecords.isEmpty())
            assertTrue(viewModel.uiState.value.growthChart.isEmpty())

            firstRecordsResponse.complete(
                Response.success(ApiResponse(success = true, data = listOf(record())))
            )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.growthRecords.isEmpty())
            assertTrue(viewModel.uiState.value.growthChart.isEmpty())
            assertEquals(false, viewModel.uiState.value.isGrowthLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveMedicalProfile_ignoresStaleResultAfterProfileSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstProfile = profile().copy(id = 10L, name = "Hồ sơ A")
            val secondProfile = profile().copy(id = 20L, name = "Hồ sơ B")
            val updateResponse = CompletableDeferred<Result<Unit>>()
            val repository = FakeMedicalProfileDataSource().apply {
                getProfileHandler = { profileId ->
                    if (profileId == 10L) Result.success(firstProfile)
                    else Result.success(secondProfile)
                }
                updateProfileHandler = { updateResponse.await() }
            }
            val viewModel = UserMedicalViewModel(repository, FakeGrowthApi())

            viewModel.loadProfile(10L)
            advanceUntilIdle()
            viewModel.saveMedicalProfile(10L)
            runCurrent()

            viewModel.loadProfile(20L)
            advanceUntilIdle()
            updateResponse.complete(Result.success(Unit))
            advanceUntilIdle()

            assertEquals("Hồ sơ B", viewModel.uiState.value.profileData?.name)
            assertNull(viewModel.uiState.value.successMessage)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }
    private fun profile(): HealthProfile {
        return HealthProfile(
            id = 10L,
            name = "Bé Na",
            role = "Con",
            age = 4,
            dateOfBirth = "2022-06-18",
            gender = "FEMALE",
            location = null,
            avatarUrl = null,
            bloodType = "A+",
            allergies = listOf("Sữa"),
            height = 95f,
            weight = 14f,
            bmi = 15.5f,
            medicalHistory = listOf(MedicalCondition("Hen nhẹ", "Theo dõi")),
            emergencyContact = null
        )
    }

    private fun record(): GrowthRecordResponse {
        return GrowthRecordResponse(
            id = 1L,
            recordDate = LocalDate.now(businessZone).toString(),
            weightKg = 12.5,
            heightCm = 85.0,
            bmi = 17.3
        )
    }

    private fun chartPoint(): GrowthChartPointResponse {
        return GrowthChartPointResponse(
            recordDate = LocalDate.now(businessZone).toString(),
            weightKg = 12.5,
            heightCm = 85.0,
            bmi = 17.3
        )
    }
}

private class FakeMedicalProfileDataSource(
    private val profile: HealthProfile? = null,
    private val updateResult: Result<Unit> = Result.success(Unit),
    private val getProfileResult: Result<HealthProfile>? = null
) : MedicalProfileDataSource {
    var getFamilyProfileCalls = 0
    var updateProfileCalls = 0
    var getProfileHandler: (suspend (Long) -> Result<HealthProfile>)? = null
    var updateProfileHandler: (suspend (Long) -> Result<Unit>)? = null

    override suspend fun getFamilyProfile(profileId: Long): Result<HealthProfile> {
        getFamilyProfileCalls += 1
        getProfileHandler?.let { return it(profileId) }
        return getProfileResult ?: profile?.let { Result.success(it) } ?: Result.failure(IllegalStateException("profile not configured"))
    }

    override suspend fun updateProfile(
        profileId: Long,
        fullName: String,
        birthday: String?,
        gender: String?,
        relationship: String,
        height: Double?,
        weight: Double?,
        bloodType: String?,
        allergy: String?,
        medicalHistory: String?,
        emergencyContactName: String?,
        emergencyContactPhone: String?
    ): Result<Unit> {
        updateProfileCalls += 1
        updateProfileHandler?.let { return it(profileId) }
        return updateResult
    }
}

private class FakeGrowthApi : GrowthApi {
    var addGrowthResponse: Response<ApiResponse<GrowthRecordResponse>> = Response.error(
        500,
        """{"message":"not configured"}""".toResponseBody("application/json".toMediaType())
    )
    var recordsResponse: Response<ApiResponse<List<GrowthRecordResponse>>> = Response.success(
        ApiResponse(success = true, data = emptyList(), message = "ok")
    )
    var chartResponse: Response<ApiResponse<List<GrowthChartPointResponse>>> = Response.success(
        ApiResponse(success = true, data = emptyList(), message = "ok")
    )
    var addGrowthCalls = 0
    var getGrowthRecordsCalls = 0
    var getGrowthChartCalls = 0
    val growthRecordPageRequests = mutableListOf<Int>()
    val growthChartPageRequests = mutableListOf<Int>()
    var getGrowthRecordsError: Throwable? = null
    var addGrowthError: Throwable? = null
    var getGrowthRecordsHandler: (suspend (Long) -> Response<ApiResponse<List<GrowthRecordResponse>>>)? = null

    override suspend fun addGrowthRecord(
        profileId: Long,
        request: GrowthRecordCreateRequest
    ): Response<ApiResponse<GrowthRecordResponse>> {
        addGrowthCalls += 1
        addGrowthError?.let { throw it }
        return addGrowthResponse
    }

    override suspend fun getGrowthRecords(profileId: Long): Response<ApiResponse<List<GrowthRecordResponse>>> {
        getGrowthRecordsCalls += 1
        getGrowthRecordsError?.let { throw it }
        getGrowthRecordsHandler?.let { return it(profileId) }
        return recordsResponse
    }

    override suspend fun getGrowthRecordsPage(
        profileId: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<GrowthRecordResponse>>> {
        growthRecordPageRequests += page
        val response = getGrowthRecords(profileId)
        if (!response.isSuccessful) {
            return Response.error(response.code(), response.errorBody()!!)
        }
        val envelope = response.body()
        val records = envelope?.data.orEmpty()
        val totalPages = if (records.isEmpty()) 0 else (records.size + size - 1) / size
        return Response.success(
            ApiResponse(
                success = envelope?.success == true,
                data = PageResponse(
                    content = records.drop(page * size).take(size),
                    page = page,
                    size = size,
                    totalElements = records.size.toLong(),
                    totalPages = totalPages,
                    last = page + 1 >= totalPages
                ),
                message = envelope?.message
            )
        )
    }

    override suspend fun getGrowthChart(profileId: Long): Response<ApiResponse<List<GrowthChartPointResponse>>> {
        getGrowthChartCalls += 1
        return chartResponse
    }

    override suspend fun getGrowthChartPage(
        profileId: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<GrowthChartPointResponse>>> {
        growthChartPageRequests += page
        val response = getGrowthChart(profileId)
        if (!response.isSuccessful) {
            return Response.error(response.code(), response.errorBody()!!)
        }
        val envelope = response.body()
        val chart = envelope?.data.orEmpty()
        val totalPages = if (chart.isEmpty()) 0 else (chart.size + size - 1) / size
        return Response.success(
            ApiResponse(
                success = envelope?.success == true,
                data = PageResponse(
                    content = chart.drop(page * size).take(size),
                    page = page,
                    size = size,
                    totalElements = chart.size.toLong(),
                    totalPages = totalPages,
                    last = page + 1 >= totalPages
                ),
                message = envelope?.message
            )
        )
    }
}
