package com.example.medicare.feature.community.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.GroupMember
import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.GroupPostComment
import com.example.medicare.feature.community.domain.model.GroupPostInteractionResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private const val INVALID_GROUP_POST_ID_MESSAGE = "Bài viết không hợp lệ"
private const val INVALID_GROUP_MEMBER_ID_MESSAGE = "Thành viên không hợp lệ"

enum class GroupPostTab(val label: String) {
    APPROVED("Bài viết"),
    MY_POSTS("Bài của tôi"),
    PENDING("Chờ duyệt")
}

data class GroupPostDetailState(
    val activeTab: GroupPostTab = GroupPostTab.APPROVED,
    val isModerator: Boolean = false,
    val canManageMembers: Boolean = false,
    val canLeaveGroup: Boolean = true,
    val approvedPosts: List<GroupPost> = emptyList(),
    val myPosts: List<GroupPost> = emptyList(),
    val pendingPosts: List<GroupPost> = emptyList(),
    val inFlightModerationPostIds: Set<Long> = emptySet(),
    val inFlightLikePostIds: Set<Long> = emptySet(),
    val isLoading: Boolean = false,
    val postLoadError: String? = null,
    val error: String? = null,
    
    // Comment Sheet State
    val isCommentSheetVisible: Boolean = false,
    val selectedPostIdForComments: Long? = null,
    val commentsList: List<GroupPostComment> = emptyList(),
    val isCommentsLoading: Boolean = false,
    val commentError: String? = null,
    val isSubmittingComment: Boolean = false,
    val inFlightEditPostIds: Set<Long> = emptySet(),

    val currentUserId: Long? = null,
    val members: List<GroupMember> = emptyList(),
    val isMembersSheetVisible: Boolean = false,
    val isMembersLoading: Boolean = false,
    val memberOperationUserId: Long? = null,
    val isLeavingGroup: Boolean = false,
    val message: String? = null
)
internal fun applyGroupPostLikeResult(
    posts: List<GroupPost>,
    interaction: GroupPostInteractionResponse,
): List<GroupPost> {
    return posts.map { post ->
        if (post.id == interaction.postId) {
            post.copy(
                likedByMe = interaction.likedByMe,
                likeCount = interaction.likeCount,
            )
        } else {
            post
        }
    }
}


class GroupPostDetailViewModel(
    private val groupId: Long,
    private val communityRepository: CommunityRepository,
    private val secureSessionManager: SecureSessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupPostDetailState())
    private val commentRequestToken = AtomicLong(0L)
    private val postLoadToken = AtomicLong(0L)
    private val membersRequestToken = AtomicLong(0L)
    val uiState: StateFlow<GroupPostDetailState> = _uiState.asStateFlow()

    private val fallbackKickReason = "Điều phối thành viên từ màn bài viết nhóm"
    private val fallbackRoleReason = "Cập nhật vai trò từ màn bài viết nhóm"
    private val allowedGroupRoles = setOf("MEMBER", "MODERATOR", "HOST")

    init {
        _uiState.update { it.copy(currentUserId = secureSessionManager.getUserId()) }
        viewModelScope.launch {
            try {
                val preview = communityRepository.preview(groupId)
                checkRole(preview.myRole, preview.joined)
            } catch (_: Exception) {
                if (secureSessionManager.getUserRole() == "ADMIN") {
                    checkRole(null, false)
                }
            }
        }
        loadPosts()
    }

    private fun rejectInvalidPostId(postId: Long): Boolean {
        if (postId > 0L) return false
        _uiState.update { it.copy(error = INVALID_GROUP_POST_ID_MESSAGE) }
        return true
    }

    private fun rejectInvalidMemberId(userId: Long): Boolean {
        if (userId > 0L) return false
        _uiState.update { it.copy(error = INVALID_GROUP_MEMBER_ID_MESSAGE) }
        return true
    }
    private fun checkRole(myRoleInGroup: String?, joined: Boolean = true) {
        val role = secureSessionManager.getUserRole()
        val normalizedAppRole = role?.removePrefix("ROLE_")?.uppercase()
        val normalizedGroupRole = myRoleInGroup?.uppercase()
        val isModerator = normalizedAppRole == "ADMIN" || normalizedGroupRole == "HOST" || normalizedGroupRole == "MODERATOR"
        val canManageMembers = normalizedAppRole == "ADMIN" || normalizedGroupRole == "HOST"
        _uiState.update { current ->
            current.copy(
                isModerator = isModerator,
                canManageMembers = canManageMembers,
                canLeaveGroup = joined,
                activeTab = if (!isModerator && current.activeTab == GroupPostTab.PENDING) {
                    GroupPostTab.APPROVED
                } else {
                    current.activeTab
                }
            )
        }
    }

    fun setTab(tab: GroupPostTab) {
        _uiState.update { it.copy(activeTab = tab) }
        loadPosts()
    }

    fun loadPosts() {
        val requestedTab = _uiState.value.activeTab
        val requestToken = postLoadToken.incrementAndGet()
        viewModelScope.launch {
            if (!isCurrentPostLoad(requestedTab, requestToken)) return@launch
            _uiState.update { it.copy(isLoading = true, postLoadError = null) }
            try {
                val posts = when (requestedTab) {
                    GroupPostTab.APPROVED -> communityRepository.posts(groupId)
                    GroupPostTab.MY_POSTS -> communityRepository.myPosts(groupId)
                    GroupPostTab.PENDING -> communityRepository.pendingPosts(groupId)
                }
                if (!isCurrentPostLoad(requestedTab, requestToken)) return@launch
                _uiState.update { state ->
                    when (requestedTab) {
                        GroupPostTab.APPROVED -> state.copy(approvedPosts = posts)
                        GroupPostTab.MY_POSTS -> state.copy(myPosts = posts)
                        GroupPostTab.PENDING -> state.copy(pendingPosts = posts)
                    }
                }
            } catch (e: Exception) {
                if (isCurrentPostLoad(requestedTab, requestToken)) {
                    _uiState.update { it.copy(postLoadError = e.userMessage("Đã có lỗi xảy ra")) }
                }
            } finally {
                if (isCurrentPostLoad(requestedTab, requestToken)) {
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    private fun isCurrentPostLoad(requestedTab: GroupPostTab, requestToken: Long): Boolean =
        requestToken == postLoadToken.get() && _uiState.value.activeTab == requestedTab

    fun approvePost(postId: Long) {
        if (rejectInvalidPostId(postId)) return
        if (_uiState.value.inFlightModerationPostIds.contains(postId)) return
        _uiState.update { it.copy(inFlightModerationPostIds = it.inFlightModerationPostIds + postId) }
        viewModelScope.launch {
            try {
                communityRepository.approvePost(postId)
                loadPosts()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.userMessage("Không thể duyệt bài viết")) }
            } finally {
                _uiState.update { it.copy(inFlightModerationPostIds = it.inFlightModerationPostIds - postId) }
            }
        }
    }

    fun rejectPost(postId: Long, reason: String) {
        if (rejectInvalidPostId(postId)) return
        if (_uiState.value.inFlightModerationPostIds.contains(postId)) return
        _uiState.update { it.copy(inFlightModerationPostIds = it.inFlightModerationPostIds + postId) }
        viewModelScope.launch {
            try {
                communityRepository.rejectPost(postId, reason)
                loadPosts()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.userMessage("Không thể từ chối bài viết")) }
            } finally {
                _uiState.update { it.copy(inFlightModerationPostIds = it.inFlightModerationPostIds - postId) }
            }
        }
    }

    fun updatePost(
        postId: Long,
        title: String,
        content: String,
        tags: String?,
        onSuccess: (() -> Unit)? = null
    ) {
        if (title.isBlank() || content.isBlank()) {
            _uiState.update { it.copy(error = "Tiêu đề và nội dung không được để trống") }
            return
        }
        var acquired = false
        _uiState.update { state ->
            if (state.inFlightEditPostIds.contains(postId)) {
                acquired = false
                state
            } else {
                acquired = true
                state.copy(inFlightEditPostIds = state.inFlightEditPostIds + postId)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                runCatching {
                    communityRepository.updatePost(postId, title.trim(), content.trim(), tags?.trim())
                }.onSuccess {
                    _uiState.update {
                        it.copy(
                            activeTab = GroupPostTab.MY_POSTS,
                            error = null,
                            message = "Bài viết đã được gửi lại để duyệt"
                        )
                    }
                    onSuccess?.invoke()
                    loadPosts()
                }.onFailure { error ->
                    _uiState.update { it.copy(error = error.userMessage("Không thể cập nhật bài viết")) }
                }
            } finally {
                _uiState.update { it.copy(inFlightEditPostIds = it.inFlightEditPostIds - postId) }
            }
        }
    }

    fun deletePost(postId: Long) {
        if (rejectInvalidPostId(postId)) return
        var acquired = false
        _uiState.update { state ->
            if (state.inFlightModerationPostIds.contains(postId)) {
                state
            } else {
                acquired = true
                state.copy(inFlightModerationPostIds = state.inFlightModerationPostIds + postId)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                runCatching {
                    communityRepository.deletePost(postId)
                }.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            approvedPosts = state.approvedPosts.filterNot { it.id == postId },
                            myPosts = state.myPosts.filterNot { it.id == postId },
                            pendingPosts = state.pendingPosts.filterNot { it.id == postId },
                            error = null,
                            message = "Đã xóa bài viết"
                        )
                    }
                    loadPosts()
                }.onFailure { error ->
                    _uiState.update { it.copy(error = error.userMessage("Không thể xóa bài viết")) }
                }
            } finally {
                _uiState.update { it.copy(inFlightModerationPostIds = it.inFlightModerationPostIds - postId) }
            }
        }
    }

    fun reportPost(postId: Long, reason: String) {
        if (rejectInvalidPostId(postId)) return
        if (reason.isBlank()) {
            _uiState.update { it.copy(error = "Vui lòng nhập lý do báo cáo") }
            return
        }
        viewModelScope.launch {
            runCatching {
                communityRepository.reportPost(postId, reason.trim())
            }.onSuccess {
                _uiState.update { it.copy(error = null, message = "Đã gửi báo cáo cho quản trị viên") }
            }.onFailure { error ->
                _uiState.update { it.copy(error = error.userMessage("Không thể báo cáo bài viết")) }
            }
        }
    }

    fun openMembersSheet() {
        _uiState.update { it.copy(isMembersSheetVisible = true, error = null) }
        loadMembers()
    }

    fun closeMembersSheet() {
        membersRequestToken.incrementAndGet()
        _uiState.update { it.copy(isMembersSheetVisible = false) }
    }

    fun loadMembers() {
        val requestToken = membersRequestToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isMembersLoading = true, error = null) }
            val result = runCatching {
                communityRepository.getMembers(groupId)
            }
            if (membersRequestToken.get() != requestToken) return@launch
            result.onSuccess { members ->
                _uiState.update { state ->
                    if (membersRequestToken.get() == requestToken) {
                        state.copy(members = members, isMembersLoading = false)
                    } else {
                        state
                    }
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    if (membersRequestToken.get() == requestToken) {
                        state.copy(
                            isMembersLoading = false,
                            error = error.userMessage("Không thể tải danh sách thành viên")
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun leaveGroup(onSuccess: () -> Unit) {
        var acquired = false
        _uiState.update { state ->
            if (state.isLeavingGroup) {
                state
            } else {
                acquired = true
                state.copy(isLeavingGroup = true, error = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                runCatching {
                    communityRepository.leave(groupId)
                }.onSuccess {
                    _uiState.update { it.copy(message = "Đã rời nhóm") }
                    onSuccess()
                }.onFailure { error ->
                    _uiState.update { it.copy(error = error.userMessage("Không thể rời nhóm")) }
                }
            } finally {
                _uiState.update { it.copy(isLeavingGroup = false) }
            }
        }
    }

    fun kickMember(userId: Long) {
        if (rejectInvalidMemberId(userId)) return
        var acquired = false
        _uiState.update { state ->
            if (state.memberOperationUserId != null) {
                state
            } else {
                acquired = true
                state.copy(memberOperationUserId = userId, error = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                runCatching {
                    communityRepository.kickMember(groupId, userId, fallbackKickReason)
                }.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            members = state.members.filterNot { it.userId == userId },
                            memberOperationUserId = null,
                            message = "Đã mời thành viên rời nhóm"
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            memberOperationUserId = null,
                            error = error.userMessage("Không thể mời thành viên rời nhóm")
                        )
                    }
                }
            } finally {
                _uiState.update { state ->
                    if (state.memberOperationUserId == userId) state.copy(memberOperationUserId = null) else state
                }
            }
        }
    }

    fun updateMemberRole(userId: Long, role: String) {
        if (rejectInvalidMemberId(userId)) return
        val normalizedRole = role.trim().uppercase()
        if (normalizedRole !in allowedGroupRoles) {
            _uiState.update { it.copy(error = "Vai trò thành viên không hợp lệ") }
            return
        }

        var acquired = false
        _uiState.update { state ->
            if (state.memberOperationUserId != null) {
                state
            } else {
                acquired = true
                state.copy(memberOperationUserId = userId, error = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                runCatching {
                    communityRepository.updateMemberRole(groupId, userId, normalizedRole, fallbackRoleReason)
                }.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            members = state.members.map { member ->
                                if (member.userId == userId) member.copy(role = normalizedRole) else member
                            },
                            memberOperationUserId = null,
                            message = "Đã cập nhật vai trò thành viên"
                        )
                    }
                    val myRole = if (userId == secureSessionManager.getUserId()) normalizedRole else null
                    if (myRole != null) checkRole(myRole, joined = true)
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            memberOperationUserId = null,
                            error = error.userMessage("Không thể cập nhật quyền thành viên")
                        )
                    }
                }
            } finally {
                _uiState.update { state ->
                    if (state.memberOperationUserId == userId) state.copy(memberOperationUserId = null) else state
                }
            }
        }
    }

    fun toggleLike(postId: Long) {
        if (rejectInvalidPostId(postId)) return
        var acquired = false
        var originalApprovedPost: GroupPost? = null
        var originalMyPost: GroupPost? = null

        _uiState.update { state ->
            if (state.inFlightLikePostIds.contains(postId)) {
                return@update state
            }

            acquired = true
            originalApprovedPost = state.approvedPosts.firstOrNull { it.id == postId }
            originalMyPost = state.myPosts.firstOrNull { it.id == postId }

            val updatePosts = { posts: List<GroupPost> ->
                posts.map { post ->
                    if (post.id == postId) {
                        val newLikedByMe = !post.likedByMe
                        val newLikeCount = if (newLikedByMe) post.likeCount + 1 else maxOf(0, post.likeCount - 1)
                        post.copy(likedByMe = newLikedByMe, likeCount = newLikeCount)
                    } else post
                }
            }
            state.copy(
                approvedPosts = updatePosts(state.approvedPosts),
                myPosts = updatePosts(state.myPosts),
                inFlightLikePostIds = state.inFlightLikePostIds + postId,
            )
        }

        if (!acquired) return

        viewModelScope.launch {
            val result = try { communityRepository.likeGroupPost(postId) } catch (error: Exception) { Result.failure(error) }
            result.onSuccess { interaction ->
                _uiState.update { state ->
                    state.copy(
                        approvedPosts = applyGroupPostLikeResult(state.approvedPosts, interaction),
                        myPosts = applyGroupPostLikeResult(state.myPosts, interaction),
                        inFlightLikePostIds = state.inFlightLikePostIds - postId,
                    )
                }
            }.onFailure {
                _uiState.update { state ->
                    state.copy(
                        approvedPosts = state.approvedPosts.restoreGroupPostLikeState(postId, originalApprovedPost),
                        myPosts = state.myPosts.restoreGroupPostLikeState(postId, originalMyPost),
                        inFlightLikePostIds = state.inFlightLikePostIds - postId,
                    )
                }
            }
        }
    }

    private fun List<GroupPost>.restoreGroupPostLikeState(
        postId: Long,
        original: GroupPost?,
    ): List<GroupPost> = if (original == null) {
        this
    } else {
        map { post ->
            if (post.id == postId) {
                post.copy(likedByMe = original.likedByMe, likeCount = original.likeCount)
            } else {
                post
            }
        }
    }

    fun openCommentSheet(postId: Long) {
        if (rejectInvalidPostId(postId)) return
        val requestToken = commentRequestToken.incrementAndGet()
        _uiState.update {
            it.copy(
                isCommentSheetVisible = true,
                selectedPostIdForComments = postId,
                commentsList = emptyList(),
                isCommentsLoading = true,
                commentError = null
            )
        }
        loadCommentsForPost(postId, requestToken)
    }

    fun closeCommentSheet() {
        if (_uiState.value.isSubmittingComment) return
        commentRequestToken.incrementAndGet()
        _uiState.update {
            it.copy(
                isCommentSheetVisible = false,
                selectedPostIdForComments = null,
                commentsList = emptyList(),
                isCommentsLoading = false
            )
        }
    }

    private fun loadCommentsForPost(postId: Long, requestToken: Long) {
        viewModelScope.launch {
            val result = communityRepository.getGroupPostComments(postId)
            _uiState.update { state ->
                if (
                    commentRequestToken.get() != requestToken ||
                    state.selectedPostIdForComments != postId ||
                    !state.isCommentSheetVisible
                ) {
                    state
                } else if (result.isSuccess) {
                    state.copy(
                        commentsList = result.getOrNull() ?: emptyList(),
                        isCommentsLoading = false
                    )
                } else {
                    state.copy(
                        commentError = (result.exceptionOrNull() ?: Exception()).userMessage("Lỗi tải bình luận"),
                        isCommentsLoading = false
                    )
                }
            }
        }
    }

    fun submitComment(content: String, onSuccess: (() -> Unit)? = null) {
        val targetPostId = _uiState.value.selectedPostIdForComments
        if (targetPostId == null || targetPostId <= 0L) {
            _uiState.update { it.copy(commentError = INVALID_GROUP_POST_ID_MESSAGE) }
            return
        }
        if (content.isBlank()) return

        var acquired = false
        _uiState.update { state ->
            if (state.isSubmittingComment) {
                acquired = false
                state
            } else {
                acquired = true
                state.copy(isSubmittingComment = true)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                val result = communityRepository.createGroupPostComment(targetPostId, content)
                if (result.isSuccess) {
                    val newComment = result.getOrThrow()
                    _uiState.update { state ->
                        val updatePosts = { posts: List<GroupPost> ->
                            posts.map { post ->
                                if (post.id == targetPostId) {
                                    post.copy(commentCount = post.commentCount + 1)
                                } else post
                            }
                        }
                        val isStillSelected = state.selectedPostIdForComments == targetPostId && state.isCommentSheetVisible
                        val updatedComments = if (isStillSelected) {
                            listOf(newComment) + state.commentsList
                        } else {
                            state.commentsList
                        }
                        state.copy(
                            commentsList = updatedComments,
                            approvedPosts = updatePosts(state.approvedPosts),
                            myPosts = updatePosts(state.myPosts)
                        )
                    }
                    onSuccess?.invoke()
                } else {
                    _uiState.update {
                        it.copy(commentError = (result.exceptionOrNull() ?: Exception()).userMessage("Không thể gửi bình luận"))
                    }
                }
            } finally {
                _uiState.update { it.copy(isSubmittingComment = false) }
            }
        }
    }

    fun clearTransientMessage() {
        _uiState.update { it.copy(error = null, message = null) }
    }

    companion object {
        fun provideFactory(
            groupId: Long,
            communityRepository: CommunityRepository,
            secureSessionManager: SecureSessionManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GroupPostDetailViewModel(groupId, communityRepository, secureSessionManager) as T
            }
        }
    }
}
