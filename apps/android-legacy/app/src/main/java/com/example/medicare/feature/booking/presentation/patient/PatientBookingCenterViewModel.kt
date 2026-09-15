package com.example.medicare.feature.booking.presentation.patient

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class PatientBookingCenterUiState(
    val bookings: List<BookingResponse> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class PatientBookingCenterViewModel(
    private val repository: BookingDataSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(PatientBookingCenterUiState())
    val uiState: StateFlow<PatientBookingCenterUiState> = _uiState.asStateFlow()
    private val loadRequestToken = AtomicLong(0L)

    fun loadBookings() {
        val requestToken = loadRequestToken.incrementAndGet()
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val bookings = repository.getMyBookings()
                if (loadRequestToken.get() != requestToken) return@launch
                _uiState.update { it.copy(isLoading = false, bookings = bookings) }
            } catch (e: Exception) {
                if (loadRequestToken.get() != requestToken) return@launch
                _uiState.update { it.copy(isLoading = false, error = e.userMessage("Không thể tải danh sách đặt lịch")) }
            }
        }
    }

    class Factory(private val repository: BookingDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PatientBookingCenterViewModel(repository) as T
        }
    }
}
