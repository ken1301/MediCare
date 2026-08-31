package com.example.medicare.feature.social.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.social.domain.model.Comment
import com.example.medicare.feature.social.domain.repository.SocialRepository
import kotlinx.coroutines.flow.Flow
import com.example.medicare.feature.social.domain.model.ReactionType

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

sealed interface CommentMutationState {
    object Idle : CommentMutationState
    object Loading : CommentMutationState
    data class Success(val comment: Comment) : CommentMutationState
    data class Error(val message: String) : CommentMutationState
}

class PostDetailViewModel(
    private val repository: SocialRepository,
    private val postId: Long,
    private val parentCommentId: Long? = null
) : ViewModel() {
    val commentsFlow: Flow<PagingData<Comment>> = repository
        .getPostComments(postId = postId, parentCommentId = parentCommentId)
        .cachedIn(viewModelScope)

    private val _mutationState = MutableStateFlow<CommentMutationState>(CommentMutationState.Idle)
    val mutationState: StateFlow<CommentMutationState> = _mutationState.asStateFlow()
    private val mutationInFlight = AtomicBoolean(false)

    fun createComment(content: String) {
        if (content.isBlank() || !mutationInFlight.compareAndSet(false, true)) return
        _mutationState.value = CommentMutationState.Loading
        viewModelScope.launch {
            try {
                repository.createComment(postId = postId, content = content, parentCommentId = null)
                    .onSuccess { comment ->
                        _mutationState.value = CommentMutationState.Success(comment)
                    }
                    .onFailure { error ->
                        _mutationState.value = CommentMutationState.Error(error.userMessage("Không thể gửi bình luận"))
                    }
            } finally {
                mutationInFlight.set(false)
                }
        }
    }

    fun createReply(parentCommentId: Long, content: String) {
        if (content.isBlank() || !mutationInFlight.compareAndSet(false, true)) return
        _mutationState.value = CommentMutationState.Loading
        viewModelScope.launch {
            try {
                repository.createComment(postId = postId, content = content, parentCommentId = parentCommentId)
                    .onSuccess { comment ->
                        _mutationState.value = CommentMutationState.Success(comment)
                    }
                    .onFailure { error ->
                        _mutationState.value = CommentMutationState.Error(error.userMessage("Không thể gửi câu trả lời"))
                    }
            } finally {
                mutationInFlight.set(false)
                }
        }
    }

    fun clearMutationState() {
        _mutationState.value = CommentMutationState.Idle
    }

    suspend fun reactToPost(): Result<com.example.medicare.feature.social.domain.model.Reaction> {
        return repository.reactToPost(postId, ReactionType.LIKE)
    }
}

class PostDetailViewModelFactory(
    private val repository: SocialRepository,
    private val postId: Long,
    private val parentCommentId: Long? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PostDetailViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PostDetailViewModel(
                repository = repository,
                postId = postId,
                parentCommentId = parentCommentId
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
