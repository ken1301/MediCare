package com.example.medicare.feature.appointment.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.appointment.data.remote.AppointmentApi
import com.example.medicare.feature.appointment.data.remote.AppointmentResponse
import com.example.medicare.feature.appointment.data.remote.CreateAppointmentRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean

private const val INVALID_PROFILE_MESSAGE = "Chưa chọn hồ sơ sức khỏe hợp lệ"
private const val INVALID_APPOINTMENT_MESSAGE = "Lịch hẹn không hợp lệ"
private const val LOAD_APPOINTMENTS_ERROR = "Không thể tải lịch hẹn"
private const val CREATE_APPOINTMENT_ERROR = "Không thể tạo lịch hẹn"
private const val CANCEL_APPOINTMENT_ERROR = "Không thể hủy lịch hẹn"
private const val COMPLETE_APPOINTMENT_ERROR = "Không thể cập nhật trạng thái"
private const val DEFAULT_APPOINTMENT_TITLE = "Khám bệnh"
private const val APPOINTMENT_PAGE_SIZE = 50
private const val MAX_APPOINTMENT_PAGE_REQUESTS = 1000

private const val MAX_APPOINTMENT_NAME_LENGTH = 200
private const val MAX_APPOINTMENT_ADDRESS_LENGTH = 500
private const val MAX_APPOINTMENT_NOTES_LENGTH = 2000

internal fun validateAppointmentCreateInput(
    profileId: Long,
    hospitalName: String,
    doctorName: String,
    isoDate: String,
    address: String?,
    notes: String?,
    now: Instant = Instant.now(),
): String? {
    if (profileId <= 0L) return INVALID_PROFILE_MESSAGE
    if (hospitalName.trim().isEmpty() || doctorName.trim().isEmpty()) {
        return "Vui lòng nhập đầy đủ cơ sở và bác sĩ"
    }
    if (hospitalName.trim().length > MAX_APPOINTMENT_NAME_LENGTH || doctorName.trim().length > MAX_APPOINTMENT_NAME_LENGTH) {
        return "Tên cơ sở và bác sĩ không được vượt quá 200 ký tự"
    }
    val scheduledAt = runCatching { Instant.parse(isoDate) }.getOrNull()
        ?: return "Thời gian hẹn không hợp lệ"
    if (!scheduledAt.isAfter(now)) return "Thời gian hẹn phải nằm trong tương lai"
    if (address?.trim()?.length ?: 0 > MAX_APPOINTMENT_ADDRESS_LENGTH) {
        return "Địa chỉ không được vượt quá 500 ký tự"
    }
    if (notes?.trim()?.length ?: 0 > MAX_APPOINTMENT_NOTES_LENGTH) {
        return "Ghi chú không được vượt quá 2000 ký tự"
    }
    return null
}

sealed class AppointmentState {
    data object Loading : AppointmentState()
    data class Error(val message: String) : AppointmentState()
    data object Empty : AppointmentState()
    data class Success(
        val upcomingAppointments: List<AppointmentItem.Upcoming>,
        val appointmentHistory: List<AppointmentItem.History>
    ) : AppointmentState()
}

sealed class AppointmentItem {
    abstract val id: Long
    abstract val title: String
    abstract val doctorName: String?
    abstract val appointmentDate: String
    abstract val status: String

    data class Upcoming(
        override val id: Long,
        override val title: String,
        override val doctorName: String?,
        override val appointmentDate: String,
        override val status: String,
        val location: String?,
        val dayOfWeek: String,
        val dayOfMonth: String
    ) : AppointmentItem()

    data class History(
        override val id: Long,
        override val title: String,
        override val doctorName: String?,
        override val appointmentDate: String,
        override val status: String,
        val location: String?,
        val displayDate: String
    ) : AppointmentItem()
}

class AppointmentViewModel(
    private val api: AppointmentApi,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _appointmentState = MutableStateFlow<AppointmentState>(AppointmentState.Loading)
    val appointmentState: StateFlow<AppointmentState> = _appointmentState.asStateFlow()

    private val _isActionLoading = MutableStateFlow(false)
    val isActionLoading: StateFlow<Boolean> = _isActionLoading.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val appointmentRequestToken = AtomicLong(0L)
    private val actionInFlight = AtomicBoolean(false)

    fun fetchAppointments(profileId: Long) {
        val requestToken = appointmentRequestToken.incrementAndGet()
        viewModelScope.launch(ioDispatcher) {
            _actionError.value = null
            if (profileId <= 0L) {
                if (appointmentRequestToken.get() == requestToken) {
                    _appointmentState.value = AppointmentState.Error(INVALID_PROFILE_MESSAGE)
                }
                return@launch
            }

            if (appointmentRequestToken.get() != requestToken) return@launch
            _appointmentState.value = AppointmentState.Loading
            try {
                val responses = fetchAllAppointmentPages(profileId) {
                    appointmentRequestToken.get() != requestToken
                } ?: return@launch
                if (appointmentRequestToken.get() != requestToken) return@launch
                if (responses.isEmpty()) {
                    _appointmentState.value = AppointmentState.Empty
                    return@launch
                }

                val now = ZonedDateTime.now()
                val upcoming = mutableListOf<Pair<AppointmentItem.Upcoming, Instant>>()
                val history = mutableListOf<Pair<AppointmentItem.History, Instant>>()

                for (res in responses) {
                    if (res.id <= 0L || res.healthProfileId != profileId) continue
                    val date = parseAppointmentDate(res.appointmentDate)
                    val status = res.status.uppercase()
                    val title = res.hospitalName?.takeIf { it.isNotBlank() } ?: DEFAULT_APPOINTMENT_TITLE

                    if (date != null && date.isAfter(now) && status == "SCHEDULED") {
                        upcoming.add(
                            AppointmentItem.Upcoming(
                                id = res.id,
                                title = title,
                                doctorName = res.doctorName,
                                appointmentDate = res.appointmentDate,
                                status = status,
                                location = res.address,
                                dayOfWeek = mapDayOfWeek(date.dayOfWeek.value),
                                dayOfMonth = date.dayOfMonth.toString().padStart(2, '0')
                            ) to date.toInstant()
                        )
                    } else if (date != null) {
                        history.add(
                            AppointmentItem.History(
                                id = res.id,
                                title = title,
                                doctorName = res.doctorName,
                                appointmentDate = res.appointmentDate,
                                status = status,
                                location = res.address,
                                displayDate = "${date.dayOfMonth.toString().padStart(2, '0')}/${date.monthValue.toString().padStart(2, '0')}/${date.year}"
                            ) to date.toInstant()
                        )
                    }
                }

                val sortedUpcoming = upcoming.sortedBy { it.second }.map { it.first }
                val sortedHistory = history.sortedByDescending { it.second }.map { it.first }

                if (appointmentRequestToken.get() != requestToken) return@launch
                _appointmentState.value = if (sortedUpcoming.isEmpty() && sortedHistory.isEmpty()) {
                    AppointmentState.Empty
                } else {
                    AppointmentState.Success(
                        upcomingAppointments = sortedUpcoming,
                        appointmentHistory = sortedHistory
                    )
                }
            } catch (e: Exception) {
                if (appointmentRequestToken.get() == requestToken) {
                    _appointmentState.value = AppointmentState.Error(e.userMessage(LOAD_APPOINTMENTS_ERROR))
                }
            }
        }
    }

    private suspend fun fetchAllAppointmentPages(
        profileId: Long,
        shouldStop: () -> Boolean
    ): List<AppointmentResponse>? {
        val appointments = mutableListOf<AppointmentResponse>()
        var requestedPage = 0

        repeat(MAX_APPOINTMENT_PAGE_REQUESTS) {
            if (shouldStop()) return null
            val page = api.getAppointmentsPage(
                profileId,
                page = requestedPage,
                size = APPOINTMENT_PAGE_SIZE
            ).requireData(LOAD_APPOINTMENTS_ERROR)
            appointments += page.content
            if (page.last) return appointments

            val nextPage = page.page + 1
            if (
                nextPage <= requestedPage ||
                page.content.isEmpty() ||
                (page.totalPages > 0 && nextPage >= page.totalPages)
            ) {
                throw IllegalStateException("Phản hồi phân trang không hợp lệ")
            }
            requestedPage = nextPage
        }

        throw IllegalStateException("Danh sách phân trang vượt quá giới hạn an toàn")
    }

    fun createAppointment(
        profileId: Long,
        hospitalName: String,
        doctorName: String,
        isoDate: String,
        address: String?,
        notes: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!actionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(ioDispatcher) {
            try {
                val validationError = validateAppointmentCreateInput(
                    profileId = profileId,
                    hospitalName = hospitalName.trim(),
                    doctorName = doctorName.trim(),
                    isoDate = isoDate,
                    address = address?.trim()?.takeIf { it.isNotBlank() },
                    notes = notes?.trim()?.takeIf { it.isNotBlank() },
                )
                if (validationError != null) {
                    _actionError.value = validationError
                    kotlinx.coroutines.withContext(Dispatchers.Main) { onError(validationError) }
                    return@launch
                }

                _isActionLoading.value = true
                _actionError.value = null
                api.createAppointment(
                    CreateAppointmentRequest(
                        healthProfileId = profileId,
                        hospitalName = hospitalName.trim(),
                        doctorName = doctorName.trim(),
                        appointmentDate = isoDate,
                        address = address?.trim()?.takeIf { it.isNotBlank() },
                        notes = notes?.trim()?.takeIf { it.isNotBlank() }
                    )
                ).requireData(CREATE_APPOINTMENT_ERROR)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onSuccess()
                }
                fetchAppointments(profileId)
            } catch (e: Exception) {
                _actionError.value = e.userMessage(CREATE_APPOINTMENT_ERROR)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onError(e.userMessage(CREATE_APPOINTMENT_ERROR))
                }
            } finally {
                _isActionLoading.value = false
                actionInFlight.set(false)
            }
        }
    }
    fun cancelAppointment(appointmentId: Long, profileId: Long) {
        if (!actionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(ioDispatcher) {
            try {
                if (appointmentId <= 0L) {
                    _actionError.value = INVALID_APPOINTMENT_MESSAGE
                    return@launch
                }
                if (profileId <= 0L) {
                    _actionError.value = INVALID_PROFILE_MESSAGE
                    return@launch
                }

                _isActionLoading.value = true
                _actionError.value = null
                api.cancelAppointment(appointmentId).requireData(CANCEL_APPOINTMENT_ERROR)
                fetchAppointments(profileId)
            } catch (e: Exception) {
                _actionError.value = e.userMessage(CANCEL_APPOINTMENT_ERROR)
            } finally {
                _isActionLoading.value = false
                actionInFlight.set(false)
            }
        }
    }
    fun completeAppointment(appointmentId: Long, profileId: Long) {
        if (!actionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(ioDispatcher) {
            try {
                if (appointmentId <= 0L) {
                    _actionError.value = INVALID_APPOINTMENT_MESSAGE
                    return@launch
                }
                if (profileId <= 0L) {
                    _actionError.value = INVALID_PROFILE_MESSAGE
                    return@launch
                }

                _isActionLoading.value = true
                _actionError.value = null
                api.completeAppointment(appointmentId).requireData(COMPLETE_APPOINTMENT_ERROR)
                fetchAppointments(profileId)
            } catch (e: Exception) {
                _actionError.value = e.userMessage(COMPLETE_APPOINTMENT_ERROR)
            } finally {
                _isActionLoading.value = false
                actionInFlight.set(false)
            }
        }
    }
    private fun parseAppointmentDate(value: String): ZonedDateTime? {
        return runCatching { ZonedDateTime.parse(value).withZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
            ?: runCatching { Instant.parse(value).atZone(ZoneId.systemDefault()) }.getOrNull()
    }

    private fun mapDayOfWeek(dayValue: Int): String {
        return when (dayValue) {
            1 -> "T2"
            2 -> "T3"
            3 -> "T4"
            4 -> "T5"
            5 -> "T6"
            6 -> "T7"
            7 -> "CN"
            else -> "--"
        }
    }
}

class AppointmentViewModelFactory(
    private val api: AppointmentApi
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppointmentViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AppointmentViewModel(api) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
