package com.example.medicare.feature.dashboard.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.auth.data.remote.AuthApi
import com.example.medicare.feature.auth.domain.model.UserInfo
import com.example.medicare.feature.dashboard.data.remote.DashboardApi
import com.example.medicare.feature.dashboard.domain.model.DashboardResponse
import com.example.medicare.feature.dashboard.domain.model.DashboardTask
import com.example.medicare.feature.dashboard.domain.model.Family
import com.example.medicare.feature.dashboard.domain.model.Member
import com.example.medicare.feature.dashboard.domain.model.dashboardMemberSelectorId
import com.example.medicare.feature.family.data.repository.FamilyRepository
import com.example.medicare.feature.family.domain.model.FamilyDetailResponse
import com.example.medicare.feature.family.domain.model.FamilySummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

internal class DashboardRequestGate {
    private val generation = AtomicLong(0L)

    fun next(): Long = generation.incrementAndGet()

    fun isCurrent(requestId: Long): Boolean = generation.get() == requestId
}

sealed class DashboardState {
    data object Loading : DashboardState()

    data class Success(
        val data: DashboardResponse,
        val tasks: List<DashboardTask>,
        val tomorrowTasks: List<DashboardTask>,
        val unreadCount: Int,
        val aiSummaryText: String,
        val warning: String? = null
    ) : DashboardState()

    data class Error(val error: String) : DashboardState()
}

class DashboardViewModel(
    private val dashboardApi: DashboardApi,
    private val authApi: AuthApi,
    private val familyRepository: FamilyRepository,
    private val secureSessionManager: SecureSessionManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val autoStart: Boolean = true
) : ViewModel() {

    private val _dashboardState = MutableStateFlow<DashboardState>(DashboardState.Loading)
    val dashboardState: StateFlow<DashboardState> = _dashboardState.asStateFlow()

    private val _currentFamilyId = MutableStateFlow<String?>(secureSessionManager.getFamilyId())
    val currentFamilyId: StateFlow<String?> = _currentFamilyId.asStateFlow()

    private val _selectedMemberId = MutableStateFlow<String?>(null)
    val selectedMemberId: StateFlow<String?> = _selectedMemberId.asStateFlow()

    private val _currentProfileId = MutableStateFlow<Long?>(secureSessionManager.getActiveProfileId())
    val currentProfileId: StateFlow<Long?> = _currentProfileId.asStateFlow()

    private val _currentUser = MutableStateFlow<UserInfo?>(null)
    val currentUser: StateFlow<UserInfo?> = _currentUser.asStateFlow()

    @Volatile
    private var memberProfileMap: Map<String, Long?> = emptyMap()
    @Volatile
    private var hasInitializedProfileSelection = false
    private var pendingFamilySelection: String? = null
    @Volatile
    private var dashboardLoadJob: Job? = null
    private val dashboardRequestGate = DashboardRequestGate()

    init {
        if (autoStart) {
            fetchCurrentUser()
            observeSessionState()
        }
    }

    private fun observeSessionState() {
        viewModelScope.launch {
            secureSessionManager.familyIdFlow.collect { familyId ->
                val previousFamilyId = _currentFamilyId.value
                val pendingFamilyId = pendingFamilySelection
                if (pendingFamilyId != null && familyId != pendingFamilyId) {
                    return@collect
                }
                if (pendingFamilyId != null && familyId == pendingFamilyId) {
                    pendingFamilySelection = null
                    _currentFamilyId.value = familyId
                    return@collect
                }
                _currentFamilyId.value = familyId
                if (previousFamilyId != familyId) {
                    fetchDashboard()
                }
            }
        }
        viewModelScope.launch {
            secureSessionManager.activeProfileIdFlow.collect { profileId ->
                _currentProfileId.value = profileId
                if (profileId != null) {
                    _selectedMemberId.value = memberProfileMap.entries
                        .firstOrNull { it.value == profileId }
                        ?.key
                }
            }
        }
        viewModelScope.launch {
            secureSessionManager.userAvatarFlow.collect { newAvatarUrl ->
                val currentState = _dashboardState.value
                if (currentState is DashboardState.Success) {
                    val currentUserId = _currentUser.value?.id ?: secureSessionManager.getUserId()
                    val updatedMembers = currentState.data.members.map { member ->
                        if (currentUserId != null && member.userId == currentUserId) {
                            member.copy(avatarUrl = newAvatarUrl)
                        } else {
                            member
                        }
                    }
                    _dashboardState.value = currentState.copy(
                        data = currentState.data.copy(members = updatedMembers)
                    )
                }
            }
        }
    }

    fun fetchCurrentUser() {
        viewModelScope.launch(ioDispatcher) {
            runCatching { authApi.getMe().requireData("Không thể tải thông tin tài khoản") }
                .getOrNull()
                ?.let { user ->
                    secureSessionManager.saveUserIdSync(user.id)
                    secureSessionManager.saveUserRoleSync(user.role)
                    withContext(Dispatchers.Main.immediate) {
                        _currentUser.value = user
                        fetchDashboard()
                    }
                }
        }
    }

    fun fetchDashboard() {
        launchDashboardLoad(dashboardRequestGate.next())
    }

    private fun launchDashboardLoad(requestId: Long) {
        if (!isCurrentDashboardRequest(requestId)) return
        dashboardLoadJob?.cancel()
        dashboardLoadJob = viewModelScope.launch(ioDispatcher) {
            if (!isCurrentDashboardRequest(requestId)) return@launch
            if (!setDashboardStateIfCurrent(requestId, DashboardState.Loading)) return@launch

            val familiesResult = familyRepository.getMyFamilyList()
            if (!isCurrentDashboardRequest(requestId)) return@launch
            val families = familiesResult.getOrElse { error ->
                setDashboardStateIfCurrent(requestId, DashboardState.Error(
                    error.userMessage("Không thể tải dữ liệu trang chủ.")
                ))
                return@launch
            }

            if (families.isEmpty()) {
                val myProfileResult = familyRepository.getMyHealthProfile()
                if (!isCurrentDashboardRequest(requestId)) return@launch
                val personalProfileId = myProfileResult.getOrNull()?.id

                if (personalProfileId != null) {
                    val dashboardResult = runCatching {
                        dashboardApi.getDashboard(null, personalProfileId)
                            .requireData("Không thể tải dữ liệu trang chủ")
                    }
                    if (!isCurrentDashboardRequest(requestId)) return@launch
                    val backendData = dashboardResult.getOrNull() ?: DashboardResponse()
                    val tasks = backendData.todayTasks.map(::decorateDashboardTask)
                    val tomorrowTasks = backendData.tomorrowTasks.map(::decorateDashboardTask)
                    
                    val personalProfileName = myProfileResult.getOrNull()?.name ?: "Hồ sơ cá nhân"
                    val personalMember = Member(
                        selectorId = dashboardMemberSelectorId(personalProfileId, personalProfileId),
                        memberId = personalProfileId,
                        userId = _currentUser.value?.id ?: secureSessionManager.getUserId(),
                        profileId = personalProfileId,
                        name = personalProfileName,
                        avatarUrl = myProfileResult.getOrNull()?.avatarUrl
                    )
                    val mergedDashboard = backendData.copy(
                        members = listOf(personalMember)
                    )

                    val committed = withContext(Dispatchers.Main.immediate) {
                        if (!isCurrentDashboardRequest(requestId)) {
                            false
                        } else {
                            secureSessionManager.saveActiveProfileId(personalProfileId)
                            memberProfileMap = mapOf(personalMember.selectorId to personalProfileId)
                            _selectedMemberId.value = null
                            _currentProfileId.value = personalProfileId
                            _dashboardState.value = DashboardState.Success(
                                data = mergedDashboard,
                                tasks = tasks,
                                tomorrowTasks = tomorrowTasks,
                                unreadCount = mergedDashboard.unreadNotifications.toInt(),
                                aiSummaryText = buildDashboardHealthSummary(tasks),
                                warning = null
                            )
                            true
                        }
                    }
                    if (!committed) return@launch
                } else {
                    val committed = withContext(Dispatchers.Main.immediate) {
                        if (!isCurrentDashboardRequest(requestId)) {
                            false
                        } else {
                            secureSessionManager.saveActiveProfileId(null)
                            memberProfileMap = emptyMap()
                            _selectedMemberId.value = null
                            _currentProfileId.value = null
                            _dashboardState.value = DashboardState.Success(
                        data = DashboardResponse(),
                        tasks = emptyList(),
                        tomorrowTasks = emptyList(),
                        unreadCount = 0,
                        aiSummaryText = "Hãy cập nhật hồ sơ sức khỏe cá nhân để bắt đầu."
                            )
                            true
                        }
                    }
                    if (!committed) return@launch
                }
                return@launch
            }

            val activeFamily = resolveActiveFamily(families)
            val activeFamilyId = activeFamily.id.toString()
            if (_currentFamilyId.value != activeFamilyId) {
                _currentFamilyId.value = activeFamilyId
                secureSessionManager.saveFamilyId(activeFamilyId)
                if (!isCurrentDashboardRequest(requestId)) return@launch
            }

            val detailResult = familyRepository.getFamilyById(activeFamily.id)
            if (!isCurrentDashboardRequest(requestId)) return@launch
            val familyDetail = detailResult.getOrElse { error ->
                setDashboardStateIfCurrent(requestId, DashboardState.Error(
                    error.userMessage("Không thể tải gia đình đang hoạt động.")
                ))
                return@launch
            }

            val mappedFamilies = families.map { summary ->
                Family(
                    id = summary.id.toString(),
                    name = summary.name,
                    role = dashboardRoleLabel(summary.myRole),
                    memberCount = summary.memberCount
                )
            }
            val mappedMembers = familyDetail.members.mapNotNull { member ->
                val familyMemberId = member.familyMemberId?.takeIf { it > 0L }
                    ?: member.id?.takeIf { it > 0L }
                    ?: member.profileId?.takeIf { it > 0L }
                val profileId = member.profileId?.takeIf { it > 0L }
                if (familyMemberId == null) return@mapNotNull null
                Member(
                    selectorId = dashboardMemberSelectorId(profileId, familyMemberId),
                    memberId = familyMemberId,
                    userId = (member.userId ?: member.user?.id)?.takeIf { it > 0L },
                    profileId = profileId,
                    name = member.fullName,
                    avatarUrl = member.avatarUrl
                )
            }
            val mappedMemberProfileMap = mappedMembers.associate { member ->
                member.selectorId to member.profileId
            }

            val ownProfileId = resolveOwnProfileId(familyDetail)
            val shouldInitializeProfileSelection = !hasInitializedProfileSelection
            val activeProfileId = if (shouldInitializeProfileSelection) {
                resolveActiveProfileId(familyDetail, ownProfileId)
            } else {
                _currentProfileId.value
            }

            val dashboardResult = runCatching {
                dashboardApi.getDashboard(activeFamilyId, activeProfileId)
                    .requireData("Không thể tải dữ liệu trang chủ")
            }
            if (!isCurrentDashboardRequest(requestId)) return@launch
            val backendData = dashboardResult.getOrNull()
            val dashboardWarning = dashboardResult.exceptionOrNull()?.userMessage("Không thể tải dữ liệu trang chủ.")

            val mergedDashboard = (backendData ?: DashboardResponse()).copy(
                families = mappedFamilies,
                members = mappedMembers
            )

            val tasks = mergedDashboard.todayTasks.map(::decorateDashboardTask)
            val tomorrowTasks = mergedDashboard.tomorrowTasks.map(::decorateDashboardTask)

            val committed = withContext(Dispatchers.Main.immediate) {
                if (!isCurrentDashboardRequest(requestId)) {
                    false
                } else {
                    if (shouldInitializeProfileSelection) {
                        secureSessionManager.saveActiveProfileId(activeProfileId)
                    }
                    memberProfileMap = mappedMemberProfileMap
                    ownProfileId?.let { secureSessionManager.saveProfileIdSync(it) }
                    hasInitializedProfileSelection = true
                    _currentProfileId.value = activeProfileId
                    if (activeProfileId != null) {
                        _selectedMemberId.value = mappedMemberProfileMap.entries
                            .firstOrNull { it.value == activeProfileId }
                            ?.key
                    }
                    _dashboardState.value = DashboardState.Success(
                        data = mergedDashboard,
                        tasks = tasks,
                        tomorrowTasks = tomorrowTasks,
                        unreadCount = mergedDashboard.unreadNotifications.toInt(),
                        aiSummaryText = buildDashboardHealthSummary(tasks),
                        warning = dashboardWarning
                    )
                    true
                }
            }
            if (!committed) return@launch
        }
    }

    fun selectMember(memberId: String?) {
        val requestId = invalidateDashboardLoad()
        val profileId = memberId?.let { memberProfileMap[it] }
        _selectedMemberId.value = memberId
        _currentProfileId.value = profileId
        secureSessionManager.saveActiveProfileId(profileId)
        launchDashboardLoad(requestId)
    }

    fun switchFamily(family: Family) {
        val requestId = invalidateDashboardLoad()
        pendingFamilySelection = family.id
        _currentFamilyId.value = family.id
        _selectedMemberId.value = null
        _currentProfileId.value = null
        hasInitializedProfileSelection = false
        secureSessionManager.saveActiveProfileId(null)
        secureSessionManager.saveFamilyId(family.id)
        launchDashboardLoad(requestId)
    }

    private fun resolveActiveFamily(families: List<FamilySummary>): FamilySummary {
        val currentId = _currentFamilyId.value?.toLongOrNull()
        return families.firstOrNull { it.id == currentId } ?: families.first()
    }

    private fun resolveOwnProfileId(familyDetail: FamilyDetailResponse): Long? {
        val currentUserId = _currentUser.value?.id ?: return null
        return familyDetail.members
            .firstOrNull { it.userId == currentUserId || it.user?.id == currentUserId }
            ?.profileId
            ?.takeIf { it > 0L }
    }

    private fun resolveActiveProfileId(
        familyDetail: FamilyDetailResponse,
        ownProfileId: Long?
    ): Long? {
        val savedProfileId = secureSessionManager.getActiveProfileId()
        val validProfileIds = familyDetail.members.mapNotNull { it.profileId?.takeIf { profileId -> profileId > 0L } }
        return when {
            savedProfileId != null && validProfileIds.contains(savedProfileId) -> savedProfileId
            ownProfileId != null -> ownProfileId
            else -> null
        }
    }

    private fun isCurrentDashboardRequest(requestId: Long): Boolean =
        dashboardRequestGate.isCurrent(requestId)

    private suspend fun setDashboardStateIfCurrent(
        requestId: Long,
        state: DashboardState
    ): Boolean = withContext(Dispatchers.Main.immediate) {
        if (!isCurrentDashboardRequest(requestId)) {
            false
        } else {
            _dashboardState.value = state
            true
        }
    }

    private fun invalidateDashboardLoad(): Long {
        val requestId = dashboardRequestGate.next()
        dashboardLoadJob?.cancel()
        return requestId
    }
}

class DashboardViewModelFactory(
    private val dashboardApi: DashboardApi,
    private val authApi: AuthApi,
    private val familyRepository: FamilyRepository,
    private val secureSessionManager: SecureSessionManager
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return DashboardViewModel(
                dashboardApi = dashboardApi,
                authApi = authApi,
                familyRepository = familyRepository,
                secureSessionManager = secureSessionManager
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
