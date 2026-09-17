package com.example.medicare.feature.dashboard.presentation

import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.network.MediaUploadResponse
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.data.storage.SessionEvent
import com.example.medicare.core.data.storage.SessionGeneration
import com.example.medicare.feature.auth.data.remote.AuthApi
import com.example.medicare.feature.auth.domain.model.AuthResponse
import com.example.medicare.feature.auth.domain.model.ForgotPasswordRequest
import com.example.medicare.feature.auth.domain.model.GoogleLoginRequest
import com.example.medicare.feature.auth.domain.model.LoginRequest
import com.example.medicare.feature.auth.domain.model.RefreshTokenRequest
import com.example.medicare.feature.auth.domain.model.RegisterRequest
import com.example.medicare.feature.auth.domain.model.ResetPasswordRequest
import com.example.medicare.feature.auth.domain.model.UpdateCurrentUserRequest
import com.example.medicare.feature.auth.domain.model.UserInfo
import com.example.medicare.feature.dashboard.data.remote.DashboardApi
import com.example.medicare.feature.dashboard.domain.model.DashboardResponse
import com.example.medicare.feature.family.data.remote.FamilyApi
import com.example.medicare.feature.family.data.repository.FamilyRepository
import com.example.medicare.feature.family.domain.model.CreateDependentRequest
import com.example.medicare.feature.family.domain.model.CreateFamilyRequest
import com.example.medicare.feature.family.domain.model.FamilyChatPageResponse
import com.example.medicare.feature.family.domain.model.FamilyDetailResponse
import com.example.medicare.feature.family.domain.model.FamilyInvitationItem
import com.example.medicare.feature.family.domain.model.FamilyJoinCodeResponse
import com.example.medicare.feature.family.domain.model.FamilyMemberSummary
import com.example.medicare.feature.family.domain.model.FamilyResponse
import com.example.medicare.feature.family.domain.model.FamilySummary
import com.example.medicare.feature.family.domain.model.InviteMemberRequest
import com.example.medicare.feature.family.domain.model.JoinFamilyByCodeRequest
import com.example.medicare.feature.family.domain.model.UpdateFullProfileRequest
import com.example.medicare.feature.family.domain.model.UpdateInvitationRequest
import com.example.medicare.feature.family.domain.model.UpdateMedicalInfoRequest
import com.example.medicare.feature.family.domain.model.UpdateProfileDetailsRequest
import com.example.medicare.model.RawHealthProfileResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MultipartBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException


@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @Test
    fun fetchDashboard_familyListIOExceptionWithUrl_masksUrlAndTransitionsToErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: DashboardViewModel? = null
        try {
            val sessionManager = createFakeSecureSessionManager()
            val familyApi = FakeFamilyApi().apply {
                familyListException = IOException("Failed to connect to http://internal-family-service:8080/api/v1/families/my-list")
            }
            val familyRepository = FamilyRepository(familyApi, sessionManager)
            val authApi = FakeAuthApi()
            val dashboardApi = FakeDashboardApi()

            val vm = DashboardViewModel(
                dashboardApi = dashboardApi,
                authApi = authApi,
                familyRepository = familyRepository,
                secureSessionManager = sessionManager,
                ioDispatcher = dispatcher,
                autoStart = false
            )
            viewModel = vm
            vm.fetchDashboard()
            advanceUntilIdle()

            val state = vm.dashboardState.value

            assertTrue(state is DashboardState.Error)
            val errorState = state as DashboardState.Error
            assertEquals("Không thể tải dữ liệu trang chủ.", errorState.error)
            assertFalse(errorState.error.contains("http://"))
        } finally {
            viewModel?.viewModelScope?.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchDashboard_familyDetailIOExceptionWithUrl_masksUrlAndTransitionsToErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: DashboardViewModel? = null
        try {
            val sessionManager = createFakeSecureSessionManager()
            val familyApi = FakeFamilyApi().apply {
                familyListResponse = Response.success(
                    ApiResponse(success = true, data = listOf(FamilySummary(id = 1L, name = "Gia đình Medicare", memberCount = 2, myRole = "OWNER", ownerName = "Owner")), message = "ok")
                )
                familyDetailException = IOException("Failed to connect to http://internal-family-service:8080/api/v1/families/1")
            }
            val familyRepository = FamilyRepository(familyApi, sessionManager)
            val authApi = FakeAuthApi()
            val dashboardApi = FakeDashboardApi()

            val vm = DashboardViewModel(
                dashboardApi = dashboardApi,
                authApi = authApi,
                familyRepository = familyRepository,
                secureSessionManager = sessionManager,
                ioDispatcher = dispatcher,
                autoStart = false
            )
            viewModel = vm
            vm.fetchDashboard()
            advanceUntilIdle()

            val state = vm.dashboardState.value

            assertTrue(state is DashboardState.Error)
            val errorState = state as DashboardState.Error
            assertEquals("Không thể tải gia đình đang hoạt động.", errorState.error)
            assertFalse(errorState.error.contains("http://"))
        } finally {
            viewModel?.viewModelScope?.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchDashboard_dashboardWarningIOExceptionWithUrl_masksUrlInWarningState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: DashboardViewModel? = null
        try {
            val sessionManager = createFakeSecureSessionManager()
            val familyApi = FakeFamilyApi().apply {
                familyListResponse = Response.success(
                    ApiResponse(success = true, data = listOf(FamilySummary(id = 1L, name = "Gia đình Medicare", memberCount = 1, myRole = "OWNER", ownerName = "Owner")), message = "ok")
                )
                familyDetailResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = FamilyDetailResponse(
                            id = 1L,
                            name = "Gia đình Medicare",
                            ownerId = 1L,
                            ownerUserId = 100L,
                            memberCount = 1,
                            createdAt = "2026-01-01T00:00:00Z",
                            members = listOf(
                                FamilyMemberSummary(id = 1L, familyMemberId = 1L, profileId = 10L, userId = 100L, user = null, fullName = "Test User", role = "OWNER", avatarUrl = null)
                            )
                        ),
                        message = "ok"
                    )
                )
            }
            val familyRepository = FamilyRepository(familyApi, sessionManager)
            val authApi = FakeAuthApi()
            val dashboardApi = FakeDashboardApi().apply {
                dashboardException = IOException("Failed to connect to http://internal-dashboard-service:8080/api/v1/dashboard")
            }

            val vm = DashboardViewModel(
                dashboardApi = dashboardApi,
                authApi = authApi,
                familyRepository = familyRepository,
                secureSessionManager = sessionManager,
                ioDispatcher = dispatcher,
                autoStart = false
            )
            viewModel = vm
            vm.fetchDashboard()
            advanceUntilIdle()

            val state = vm.dashboardState.value

            assertTrue(state is DashboardState.Success)
            val successState = state as DashboardState.Success
            assertEquals("Không thể tải dữ liệu trang chủ.", successState.warning)
            assertFalse(successState.warning?.contains("http://") == true)
        } finally {
            viewModel?.viewModelScope?.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun fetchDashboard_success_updatesStateWithDashboardDataAndNoWarning() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var viewModel: DashboardViewModel? = null
        try {
            val sessionManager = createFakeSecureSessionManager()
            val familyApi = FakeFamilyApi().apply {
                familyListResponse = Response.success(
                    ApiResponse(success = true, data = listOf(FamilySummary(id = 1L, name = "Gia đình Medicare", memberCount = 1, myRole = "OWNER", ownerName = "Owner")), message = "ok")
                )
                familyDetailResponse = Response.success(
                    ApiResponse(
                        success = true,
                        data = FamilyDetailResponse(
                            id = 1L,
                            name = "Gia đình Medicare",
                            ownerId = 1L,
                            ownerUserId = 100L,
                            memberCount = 1,
                            createdAt = "2026-01-01T00:00:00Z",
                            members = listOf(
                                FamilyMemberSummary(id = 1L, familyMemberId = 1L, profileId = 10L, userId = 100L, user = null, fullName = "Test User", role = "OWNER", avatarUrl = null)
                            )
                        ),
                        message = "ok"
                    )
                )
            }
            val familyRepository = FamilyRepository(familyApi, sessionManager)
            val authApi = FakeAuthApi()
            val dashboardApi = FakeDashboardApi().apply {
                dashboardResponse = Response.success(
                    ApiResponse(success = true, data = DashboardResponse(), message = "ok")
                )
            }

            val vm = DashboardViewModel(
                dashboardApi = dashboardApi,
                authApi = authApi,
                familyRepository = familyRepository,
                secureSessionManager = sessionManager,
                ioDispatcher = dispatcher,
                autoStart = false
            )
            viewModel = vm
            vm.fetchDashboard()
            advanceUntilIdle()

            val state = vm.dashboardState.value

            assertTrue(state is DashboardState.Success)
            val successState = state as DashboardState.Success
            assertNull(successState.warning)
        } finally {
            viewModel?.viewModelScope?.cancel()
            Dispatchers.resetMain()
        }
    }
}

private fun createFakeSecureSessionManager(): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    val sessionManager = unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager

    val storage = mutableMapOf<String, Any?>()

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

    setField("encryptedPrefs", fakePrefs)
    setField("sessionGeneration", SessionGeneration())
    setField("_tokenFlow", MutableStateFlow<String?>(null))
    setField("_refreshTokenFlow", MutableStateFlow<String?>(null))
    setField("_sessionEvents", MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1))
    setField("_familyIdFlow", MutableStateFlow<String?>(null))
    setField("_activeProfileIdFlow", MutableStateFlow<Long?>(null))
    setField("_userRoleFlow", MutableStateFlow<String?>(null))
    setField("_userEmailFlow", MutableStateFlow<String?>(null))
    setField("_userNameFlow", MutableStateFlow<String?>(null))
    setField("_userAvatarFlow", MutableStateFlow<String?>(null))

    return sessionManager
}

private class FakeDashboardApi : DashboardApi {
    var dashboardResponse: Response<ApiResponse<DashboardResponse>>? = null
    var dashboardException: Throwable? = null

    override suspend fun getDashboard(
        familyId: String?,
        profileId: Long?
    ): Response<ApiResponse<DashboardResponse>> {
        dashboardException?.let { throw it }
        return dashboardResponse ?: Response.success(ApiResponse(success = true, data = DashboardResponse(), message = "ok"))
    }
}

private class FakeAuthApi : AuthApi {
    var userMeResponse: Response<ApiResponse<UserInfo>> = Response.success(
        ApiResponse(
            success = true,
            data = UserInfo(id = 100L, email = "test@example.com", fullName = "Test User", role = "USER"),
            message = "ok"
        )
    )

    override suspend fun getMe(): Response<ApiResponse<UserInfo>> = userMeResponse

    override suspend fun updateCurrentUser(request: UpdateCurrentUserRequest): Response<ApiResponse<UserInfo>> = TODO("Not implemented")
    override suspend fun login(request: LoginRequest): Response<ApiResponse<AuthResponse>> = TODO("Not implemented")
    override suspend fun register(request: RegisterRequest): Response<ApiResponse<AuthResponse>> = TODO("Not implemented")
    override suspend fun loginWithGoogle(request: GoogleLoginRequest): Response<ApiResponse<AuthResponse>> = TODO("Not implemented")
    override suspend fun refresh(request: RefreshTokenRequest): Response<ApiResponse<AuthResponse>> = TODO("Not implemented")
    override suspend fun logout(request: RefreshTokenRequest): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun forgotPassword(request: ForgotPasswordRequest): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun resetPassword(request: ResetPasswordRequest): Response<ApiResponse<Unit>> = TODO("Not implemented")
}

private class FakeFamilyApi : FamilyApi {
    var familyListResponse: Response<ApiResponse<List<FamilySummary>>>? = null
    var familyListException: Throwable? = null
    var familyDetailResponse: Response<ApiResponse<FamilyDetailResponse>>? = null
    var familyDetailException: Throwable? = null
    var myHealthProfileResponse: Response<ApiResponse<RawHealthProfileResponse>>? = null
    var myHealthProfileException: Throwable? = null

    override suspend fun getMyFamilyList(): Response<ApiResponse<List<FamilySummary>>> {
        familyListException?.let { throw it }
        return familyListResponse ?: Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))
    }

    override suspend fun getMyFamilyListPage(page: Int, size: Int): Response<ApiResponse<PageResponse<FamilySummary>>> {
        familyListException?.let { throw it }
        val response = familyListResponse ?: Response.success(ApiResponse(success = true, data = emptyList(), message = "ok"))
        val envelope = response.body()
        val families = envelope?.data.orEmpty()
        val totalPages = if (families.isEmpty()) 0 else (families.size + size - 1) / size
        return Response.success(
            ApiResponse(
                success = response.isSuccessful && envelope?.success == true,
                data = PageResponse(
                    content = families.drop(page * size).take(size),
                    page = page,
                    size = size,
                    totalElements = families.size.toLong(),
                    totalPages = totalPages,
                    last = page + 1 >= totalPages,
                ),
                message = envelope?.message,
            )
        )
    }

    override suspend fun getFamilyById(familyId: Long): Response<ApiResponse<FamilyDetailResponse>> {
        familyDetailException?.let { throw it }
        return familyDetailResponse ?: Response.success(
            ApiResponse(
                success = true,
                data = FamilyDetailResponse(
                    id = familyId,
                    name = "Gia đình",
                    ownerId = 1L,
                    ownerUserId = 100L,
                    memberCount = 1,
                    createdAt = "2026-01-01T00:00:00Z",
                    members = emptyList()
                ),
                message = "ok"
            )
        )
    }

    override suspend fun getMyHealthProfile(): Response<ApiResponse<RawHealthProfileResponse>> {
        myHealthProfileException?.let { throw it }
        return myHealthProfileResponse ?: Response.success(
            ApiResponse(
                success = true,
                data = RawHealthProfileResponse(
                    id = 10L,
                    userId = 100L,
                    familyId = null,
                    fullName = "Test Profile",
                    dateOfBirth = null,
                    gender = null,
                    relationship = null,
                    bloodType = null,
                    allergies = null,
                    chronicDiseases = null,
                    notes = null,
                    avatarUrl = null,
                    isChild = false,
                    height = null,
                    weight = null,
                    emergencyContactName = null,
                    emergencyContactPhone = null,
                    createdAt = null,
                    updatedAt = null
                ),
                message = "ok"
            )
        )
    }

    override suspend fun getChatHistory(familyId: Long, page: Int, size: Int): Response<ApiResponse<FamilyChatPageResponse>> = TODO("Not implemented")
    override suspend fun getFamilyProfile(profileId: Long): Response<ApiResponse<RawHealthProfileResponse>> = TODO("Not implemented")
    override suspend fun createFamily(request: CreateFamilyRequest): Response<ApiResponse<FamilyResponse>> = TODO("Not implemented")
    override suspend fun createDependentProfile(request: CreateDependentRequest): Response<ApiResponse<RawHealthProfileResponse>> = TODO("Not implemented")
    override suspend fun joinFamilyByCode(request: JoinFamilyByCodeRequest): Response<ApiResponse<FamilyDetailResponse>> = TODO("Not implemented")
    override suspend fun joinFamilyByQr(image: MultipartBody.Part, role: String?): Response<ApiResponse<FamilyDetailResponse>> = TODO("Not implemented")
    override suspend fun inviteMember(familyId: Long, request: InviteMemberRequest): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun getReceivedInvitations(): Response<ApiResponse<List<FamilyInvitationItem>>> = TODO("Not implemented")
    override suspend fun getReceivedInvitationsPage(page: Int, size: Int): Response<ApiResponse<PageResponse<FamilyInvitationItem>>> =
        Response.success(ApiResponse(success = true, data = PageResponse(page = page, size = size)))
    override suspend fun getSentInvitations(): Response<ApiResponse<List<FamilyInvitationItem>>> = TODO("Not implemented")
    override suspend fun getSentInvitationsPage(page: Int, size: Int): Response<ApiResponse<PageResponse<FamilyInvitationItem>>> =
        Response.success(ApiResponse(success = true, data = PageResponse(page = page, size = size)))
    override suspend fun updateInvitationStatus(inviteId: Long, request: UpdateInvitationRequest): Response<ApiResponse<Unit>> = TODO("Not implemented")
    override suspend fun getFamilyJoinCode(): Response<ApiResponse<FamilyJoinCodeResponse>> = TODO("Not implemented")
    override suspend fun rotateFamilyJoinCode(): Response<ApiResponse<FamilyJoinCodeResponse>> = TODO("Not implemented")
    override suspend fun updateProfileDetails(profileId: Long, request: UpdateProfileDetailsRequest): Response<ApiResponse<RawHealthProfileResponse>> = TODO("Not implemented")
    override suspend fun updateProfileMedicalInfo(profileId: Long, request: UpdateMedicalInfoRequest): Response<ApiResponse<RawHealthProfileResponse>> = TODO("Not implemented")
    override suspend fun updateFullProfile(profileId: Long, request: UpdateFullProfileRequest): Response<ApiResponse<RawHealthProfileResponse>> = TODO("Not implemented")
    override suspend fun uploadMedia(file: MultipartBody.Part, category: String?): Response<ApiResponse<MediaUploadResponse>> = TODO("Not implemented")
}
