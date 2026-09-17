package com.example.medicare.feature.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.booking.domain.model.ConsultationThreadInboxResponse
import com.example.medicare.core.data.network.userMessage
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConsultationInboxUiState(
    val threads: List<ConsultationThreadInboxResponse> = emptyList(),
    val isLoading: Boolean = false,
    val page: Int = 0,
    val lastPage: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null
)

class ConsultationInboxViewModel(
    private val repository: BookingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConsultationInboxUiState())
    val uiState: StateFlow<ConsultationInboxUiState> = _uiState.asStateFlow()
    private val loadToken = AtomicLong(0L)

    fun loadInbox() {
        val requestToken = loadToken.incrementAndGet()
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                page = 0,
                lastPage = true,
                error = null
            )
        }
        viewModelScope.launch {
            val result = repository.getConsultationInboxPage(page = 0, size = PAGE_SIZE)
            if (loadToken.get() != requestToken) return@launch
            result.onSuccess { threads ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        threads = threads.content,
                        page = threads.page,
                        lastPage = threads.last,
                        error = null
                    )
                }
            }.onFailure { error ->
                _uiState.update { it.copy(isLoading = false, error = error.userMessage("Không thể tải danh sách tư vấn")) }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.lastPage) return
        val requestToken = loadToken.get()
        val nextPage = state.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, error = null) }
            val result = repository.getConsultationInboxPage(page = nextPage, size = PAGE_SIZE)
            if (loadToken.get() != requestToken) return@launch
            result.onSuccess { page ->
                _uiState.update {
                    it.copy(
                        threads = appendDistinct(it.threads, page.content),
                        page = page.page,
                        lastPage = page.last,
                        isLoadingMore = false,
                        error = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        error = error.userMessage("Không thể tải thêm tư vấn")
                    )
                }
            }
        }
    }

    fun refresh() = loadInbox()

    private fun appendDistinct(
        existing: List<ConsultationThreadInboxResponse>,
        additions: List<ConsultationThreadInboxResponse>
    ): List<ConsultationThreadInboxResponse> {
        val existingIds = existing.asSequence().map { it.id }.toHashSet()
        return existing + additions.filter { existingIds.add(it.id) }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }

    class Factory(private val repository: BookingRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConsultationInboxViewModel(repository) as T
        }
    }
}
