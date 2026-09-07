package com.example.medicare.feature.booking.presentation.doctorworkspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import com.example.medicare.core.data.network.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.launch

private const val APPROVE_EMPTY_RESPONSE_MESSAGE = "Thiếu dữ liệu phản hồi khi chấp nhận yêu cầu"
private const val DOCTOR_WORKSPACE_FALLBACK_ERROR = "Có lỗi xảy ra"
private const val CONFIRM_SCHEDULE_ERROR = "Không thể xác nhận lịch"
private const val INVALID_BOOKING_ID_MESSAGE = "Yêu cầu đặt lịch không hợp lệ"

data class DoctorWorkspaceUiState(
    val bookings: List<BookingResponse> = emptyList(),
    val isLoading: Boolean = false,
    val busyBookingIds: Set<Long> = emptySet(),
    val error: String? = null
)

class DoctorWorkspaceViewModel(
    private val repository: BookingDataSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(DoctorWorkspaceUiState())
    val uiState: StateFlow<DoctorWorkspaceUiState> = _uiState.asStateFlow()
    private val actionClaims = ConcurrentHashMap.newKeySet<Long>()
    private val bookingsRequestToken = AtomicLong(0L)

    init {
        loadBookings()
    }

    fun loadBookings() {
        val requestToken = bookingsRequestToken.incrementAndGet()
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val bookings = repository.getDoctorBookings()
                if (requestToken != bookingsRequestToken.get()) return@launch
                val deduped = prioritizeDoctorWorkspaceBookings(bookings)
                _uiState.update { current ->
                    if (requestToken == bookingsRequestToken.get()) {
                        current.copy(isLoading = false, bookings = deduped)
                    } else {
                        current
                    }
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    if (requestToken == bookingsRequestToken.get()) {
                        current.copy(
                            isLoading = false,
                            error = e.userMessage(DOCTOR_WORKSPACE_FALLBACK_ERROR)
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun approveBooking(id: Long, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (id <= 0L) {
            _uiState.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            onError(INVALID_BOOKING_ID_MESSAGE)
            return
        }
        if (!actionClaims.add(id)) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingIds = it.busyBookingIds + id, error = null) }
            try {
                val result = repository.approveBooking(id)
                if (result.isSuccess) {
                    val approved = result.getOrNull()
                        ?: run {
                            _uiState.update {
                                it.copy(error = APPROVE_EMPTY_RESPONSE_MESSAGE, busyBookingIds = it.busyBookingIds - id)
                            }
                            onError(APPROVE_EMPTY_RESPONSE_MESSAGE)
                            return@launch
                        }

                    val updatedBookings = _uiState.value.bookings.map {
                        if (it.id == id) approved else it
                    }
                    _uiState.update {
                        it.copy(bookings = updatedBookings, busyBookingIds = it.busyBookingIds - id, error = null)
                    }
                    onSuccess()
                } else {
                    val message = result.exceptionOrNull()?.userMessage(DOCTOR_WORKSPACE_FALLBACK_ERROR)
                        ?: DOCTOR_WORKSPACE_FALLBACK_ERROR
                    _uiState.update { it.copy(error = message, busyBookingIds = it.busyBookingIds - id) }
                    onError(message)
                }
            } catch (e: Exception) {
                val message = e.userMessage(DOCTOR_WORKSPACE_FALLBACK_ERROR)
                _uiState.update { it.copy(error = message, busyBookingIds = it.busyBookingIds - id) }
                onError(message)
            } finally {
                actionClaims.remove(id)
            }
        }
    }
    fun confirmSchedule(
        id: Long,
        scheduledAtIso: String,
        confirmedLocation: String?,
        confirmedNote: String?,
        requestType: BookingRequestType,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (id <= 0L) {
            _uiState.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            onError(INVALID_BOOKING_ID_MESSAGE)
            return
        }
        BookingScheduleValidation.validate(
            scheduledAtIso = scheduledAtIso,
            requestType = requestType,
            confirmedLocation = confirmedLocation,
            confirmedNote = confirmedNote
        )?.let { validationError ->
            _uiState.update { it.copy(error = validationError) }
            onError(validationError)
            return
        }
        if (!actionClaims.add(id)) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingIds = it.busyBookingIds + id, error = null) }
            try {
                val updated = repository.confirmSchedule(
                    bookingId = id,
                    scheduledAtIso = scheduledAtIso,
                    confirmedLocation = confirmedLocation,
                    confirmedNote = confirmedNote
                )
                val updatedBookings = _uiState.value.bookings.map {
                    if (it.id == id) updated else it
                }
                _uiState.update {
                    it.copy(bookings = updatedBookings, busyBookingIds = it.busyBookingIds - id, error = null)
                }
                onSuccess()
            } catch (e: Exception) {
                val message = e.userMessage(CONFIRM_SCHEDULE_ERROR)
                _uiState.update { it.copy(error = message, busyBookingIds = it.busyBookingIds - id) }
                onError(message)
            } finally {
                actionClaims.remove(id)
            }
        }
    }
    fun rejectBooking(id: Long, reason: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (id <= 0L) {
            _uiState.update { it.copy(error = INVALID_BOOKING_ID_MESSAGE) }
            onError(INVALID_BOOKING_ID_MESSAGE)
            return
        }
        if (!actionClaims.add(id)) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingIds = it.busyBookingIds + id, error = null) }
            try {
                val result = repository.rejectBooking(id, reason)
                val updatedBookings = _uiState.value.bookings.map {
                    if (it.id == id) result else it
                }
                _uiState.update {
                    it.copy(bookings = updatedBookings, busyBookingIds = it.busyBookingIds - id, error = null)
                }
                onSuccess()
            } catch (e: Exception) {
                val message = e.userMessage(DOCTOR_WORKSPACE_FALLBACK_ERROR)
                _uiState.update { it.copy(error = message, busyBookingIds = it.busyBookingIds - id) }
                onError(message)
            } finally {
                actionClaims.remove(id)
            }
        }
    }
    class Factory(private val repository: BookingDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DoctorWorkspaceViewModel(repository) as T
        }
    }
}

internal fun prioritizeDoctorWorkspaceBookings(bookings: List<BookingResponse>): List<BookingResponse> {
    val statusPriority = mapOf(
        BookingStatus.ACTIVE to 7,
        BookingStatus.APPROVED to 6,
        BookingStatus.PENDING to 5,
        BookingStatus.RESTRICTED to 4,
        BookingStatus.COMPLETED to 3,
        BookingStatus.REJECTED to 2,
        BookingStatus.CANCELLED to 1
    )

    return bookings
        .groupBy { Triple(it.patientId, it.healthProfileId, it.requestType) }
        .values
        .mapNotNull { perPatientChannel ->
            perPatientChannel.maxWithOrNull(
                compareBy<BookingResponse> { statusPriority[it.status] ?: 0 }
                    .thenBy { it.createdAt.orEmpty() }
            )
        }
        .sortedWith(
            compareByDescending<BookingResponse> { statusPriority[it.status] ?: 0 }
                .thenByDescending { it.createdAt.orEmpty() }
        )
}
