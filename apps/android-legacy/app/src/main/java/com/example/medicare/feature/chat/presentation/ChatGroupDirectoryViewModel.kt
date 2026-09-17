package com.example.medicare.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.chat.domain.model.ChatGroupPreview
import com.example.medicare.feature.community.data.repository.CommunityRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.withContext

data class ChatGroupDirectoryUiState(
    val isLoading: Boolean = true,
    val searchMine: String = "",
    val searchDiscover: String = "",
    val myGroups: List<ChatGroup> = emptyList(),
    val discoverGroups: List<ChatGroup> = emptyList(),
    val myGroupsPage: Int = 0,
    val discoverGroupsPage: Int = 0,
    val myGroupsLastPage: Boolean = true,
    val discoverGroupsLastPage: Boolean = true,
    val isLoadingMoreMine: Boolean = false,
    val isLoadingMoreDiscover: Boolean = false,
    val error: String? = null,
    val hasBlockingError: Boolean = false,
    val joiningGroupId: Long? = null,
    val previewGroup: ChatGroupPreview? = null,
    val isPreviewLoading: Boolean = false
)

@OptIn(FlowPreview::class)
class ChatGroupDirectoryViewModel(
    private val repository: CommunityRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {
    private val _uiState = MutableStateFlow(ChatGroupDirectoryUiState())
    val uiState: StateFlow<ChatGroupDirectoryUiState> = _uiState.asStateFlow()
    private val searchMineFlow = MutableStateFlow("")
    private val searchDiscoverFlow = MutableStateFlow("")
    private val mineLoadToken = AtomicLong(0L)
    private val discoverLoadToken = AtomicLong(0L)
    private val previewLoadToken = AtomicLong(0L)
    private val joinInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            searchMineFlow.debounce(300).collect { loadMineGroups(it) }
        }
        viewModelScope.launch {
            searchDiscoverFlow.debounce(300).collect { loadDiscoverGroups(it) }
        }
    }

    fun onSearchMineChange(value: String) {
        _uiState.value = _uiState.value.copy(searchMine = value)
        searchMineFlow.value = value.trim()
    }

    fun onSearchDiscoverChange(value: String) {
        _uiState.value = _uiState.value.copy(searchDiscover = value)
        searchDiscoverFlow.value = value.trim()
    }

    fun refresh() {
        viewModelScope.launch {
            loadMineGroups(_uiState.value.searchMine.trim())
            loadDiscoverGroups(_uiState.value.searchDiscover.trim())
        }
    }

    fun loadMoreMine() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMoreMine || state.myGroupsLastPage) return
        val search = state.searchMine.trim().ifBlank { null }
        val requestToken = mineLoadToken.get()
        val nextPage = state.myGroupsPage + 1
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMoreMine = true, error = null)
            try {
                val page = withContext(ioDispatcher) {
                    repository.myGroupsPage(search, nextPage, GROUP_PAGE_SIZE)
                }
                if (mineLoadToken.get() != requestToken) return@launch
                _uiState.value = _uiState.value.copy(
                    myGroups = appendDistinct(_uiState.value.myGroups, page.content),
                    myGroupsPage = page.page,
                    myGroupsLastPage = page.last,
                    isLoadingMoreMine = false
                )
            } catch (e: Exception) {
                if (mineLoadToken.get() != requestToken) return@launch
                _uiState.value = _uiState.value.copy(
                    isLoadingMoreMine = false,
                    error = e.userMessage("Không thể tải thêm nhóm của tôi")
                )
            }
        }
    }

    fun loadMoreDiscover() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMoreDiscover || state.discoverGroupsLastPage) return
        val search = state.searchDiscover.trim().ifBlank { null }
        val requestToken = discoverLoadToken.get()
        val nextPage = state.discoverGroupsPage + 1
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMoreDiscover = true, error = null)
            try {
                val page = withContext(ioDispatcher) {
                    repository.discoverGroupsPage(search, nextPage, GROUP_PAGE_SIZE)
                }
                if (discoverLoadToken.get() != requestToken) return@launch
                _uiState.value = _uiState.value.copy(
                    discoverGroups = appendDistinct(_uiState.value.discoverGroups, page.content),
                    discoverGroupsPage = page.page,
                    discoverGroupsLastPage = page.last,
                    isLoadingMoreDiscover = false
                )
            } catch (e: Exception) {
                if (discoverLoadToken.get() != requestToken) return@launch
                _uiState.value = _uiState.value.copy(
                    isLoadingMoreDiscover = false,
                    error = e.userMessage("Không thể tải thêm nhóm gợi ý")
                )
            }
        }
    }

    fun loadGroupPreview(groupId: Long) {
        val previewToken = previewLoadToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isPreviewLoading = true,
                error = null,
                hasBlockingError = false,
                previewGroup = null
            )
            try {
                val preview = withContext(ioDispatcher) {
                    repository.preview(groupId)
                }
                if (previewLoadToken.get() != previewToken) return@launch
                _uiState.value = _uiState.value.copy(
                    isPreviewLoading = false,
                    previewGroup = preview
                )
            } catch (e: Exception) {
                if (previewLoadToken.get() != previewToken) return@launch
                _uiState.value = _uiState.value.copy(
                    isPreviewLoading = false,
                    error = e.userMessage("Không thể tải chi tiết nhóm")
                )
            }
        }
    }

    fun clearPreview() {
        previewLoadToken.incrementAndGet()
        _uiState.value = _uiState.value.copy(previewGroup = null, isPreviewLoading = false)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null, hasBlockingError = false)
    }

    fun join(group: ChatGroup, onSuccess: (ChatGroup) -> Unit = {}) {
        if (!joinInFlight.compareAndSet(false, true)) return
        mineLoadToken.incrementAndGet()
        discoverLoadToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(joiningGroupId = group.id, error = null)
            try {
                val preview = withContext(ioDispatcher) {
                    repository.join(group.id)
                }
                val joinedGroup = group.toJoinedGroup(preview)
                _uiState.value = _uiState.value.copy(
                    joiningGroupId = null,
                    myGroups = listOf(joinedGroup) + _uiState.value.myGroups.filterNot { it.id == group.id },
                    discoverGroups = _uiState.value.discoverGroups.map { discoverGroup ->
                        if (discoverGroup.id == group.id) joinedGroup else discoverGroup
                    }
                )
                onSuccess(joinedGroup)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    joiningGroupId = null,
                    error = e.userMessage("Không thể tham gia nhóm")
                )
            } finally {
                _uiState.value = _uiState.value.copy(joiningGroupId = null)
                joinInFlight.set(false)
            }
        }
    }

    fun joinFromPreview(preview: ChatGroupPreview, onSuccess: (ChatGroup) -> Unit = {}) {
        if (!joinInFlight.compareAndSet(false, true)) return
        mineLoadToken.incrementAndGet()
        discoverLoadToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(joiningGroupId = preview.id, error = null)
            try {
                val updatedPreview = withContext(ioDispatcher) {
                    repository.join(preview.id)
                }
                val joinedGroup = preview.toJoinedGroup(updatedPreview)
                _uiState.value = _uiState.value.copy(
                    joiningGroupId = null,
                    previewGroup = updatedPreview,
                    myGroups = listOf(joinedGroup) + _uiState.value.myGroups.filterNot { it.id == preview.id },
                    discoverGroups = _uiState.value.discoverGroups.map { discoverGroup ->
                        if (discoverGroup.id == preview.id) joinedGroup else discoverGroup
                    }
                )
                onSuccess(joinedGroup)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    joiningGroupId = null,
                    error = e.userMessage("Không thể tham gia nhóm")
                )
            } finally {
                _uiState.value = _uiState.value.copy(joiningGroupId = null)
                joinInFlight.set(false)
            }
        }
    }

    private suspend fun loadMineGroups(search: String) {
        val loadToken = mineLoadToken.incrementAndGet()
        val currentState = _uiState.value
        _uiState.value = currentState.copy(
            isLoading = true,
            isLoadingMoreMine = false,
            myGroupsPage = 0,
            myGroupsLastPage = true,
            error = null,
            hasBlockingError = false
        )
        try {
            val query = search.ifBlank { null }
            val mine = withContext(ioDispatcher) {
                repository.myGroupsPage(query, 0, GROUP_PAGE_SIZE)
            }
            if (mineLoadToken.get() != loadToken) return
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                myGroups = mine.content,
                myGroupsPage = mine.page,
                myGroupsLastPage = mine.last,
                error = null,
                hasBlockingError = false
            )
        } catch (e: Exception) {
            if (mineLoadToken.get() != loadToken) return
            val hadPreviousData = _uiState.value.myGroups.isNotEmpty() || _uiState.value.discoverGroups.isNotEmpty()
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = e.userMessage("Không thể tải danh sách nhóm của tôi"),
                hasBlockingError = !hadPreviousData
            )
        }
    }

    private suspend fun loadDiscoverGroups(search: String) {
        val loadToken = discoverLoadToken.incrementAndGet()
        val currentState = _uiState.value
        _uiState.value = currentState.copy(
            isLoading = true,
            isLoadingMoreDiscover = false,
            discoverGroupsPage = 0,
            discoverGroupsLastPage = true,
            error = null,
            hasBlockingError = false
        )
        try {
            val query = search.ifBlank { null }
            val discover = withContext(ioDispatcher) {
                repository.discoverGroupsPage(query, 0, GROUP_PAGE_SIZE)
            }
            if (discoverLoadToken.get() != loadToken) return
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                discoverGroups = discover.content,
                discoverGroupsPage = discover.page,
                discoverGroupsLastPage = discover.last,
                error = null,
                hasBlockingError = false
            )
        } catch (e: Exception) {
            if (discoverLoadToken.get() != loadToken) return
            val hadPreviousData = _uiState.value.myGroups.isNotEmpty() || _uiState.value.discoverGroups.isNotEmpty()
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = e.userMessage("Không thể tải danh sách nhóm tất cả"),
                hasBlockingError = !hadPreviousData
            )
        }
    }

    private fun appendDistinct(existing: List<ChatGroup>, additions: List<ChatGroup>): List<ChatGroup> {
        if (additions.isEmpty()) return existing
        val existingIds = existing.asSequence().map(ChatGroup::id).toHashSet()
        return existing + additions.filter { existingIds.add(it.id) }
    }

    private companion object {
        const val GROUP_PAGE_SIZE = 30
    }
}

class ChatGroupDirectoryViewModelFactory(
    private val repository: CommunityRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatGroupDirectoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChatGroupDirectoryViewModel(repository) as T
        }
        throw IllegalArgumentException("Không tìm thấy ViewModel phù hợp")
    }
}

private fun ChatGroup.toJoinedGroup(preview: ChatGroupPreview): ChatGroup {
    return copy(
        name = name.ifBlank { preview.name },
        description = description ?: preview.description,
        category = category ?: preview.category,
        tags = tags ?: preview.tags,
        private = preview.private,
        leadDoctorId = leadDoctorId ?: preview.leadDoctorId,
        leadDoctorName = leadDoctorName ?: preview.leadDoctorName,
        memberCount = preview.memberCount,
        joined = true,
        latestMessage = latestMessage ?: "Nhóm vừa được tạo",
        isFrozen = preview.isFrozen
    )
}

private fun ChatGroupPreview.toJoinedGroup(updatedPreview: ChatGroupPreview): ChatGroup {
    return ChatGroup(
        id = id,
        name = name,
        description = description,
        category = category,
        tags = tags,
        private = private,
        leadDoctorId = leadDoctorId,
        leadDoctorName = leadDoctorName,
        memberCount = updatedPreview.memberCount,
        joined = true,
        latestMessage = "Nhóm vừa được tạo",
        latestActivityAt = null,
        isFrozen = updatedPreview.isFrozen
    )
}
