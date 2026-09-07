package com.example.medicare.feature.notifications.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.requireSuccess
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.notifications.data.remote.NotificationApi
import com.example.medicare.feature.notifications.domain.model.NotificationItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.TimeZone

private const val INVALID_NOTIFICATION_ID_MESSAGE = "Thông báo không hợp lệ"

data class NotificationsUiState(
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val notifications: List<NotificationItem> = emptyList(),
    val unreadCount: Int = 0,
    val groupedNotifications: Map<String, List<NotificationItem>> = emptyMap(),
    val error: String? = null
)

class NotificationsCenterViewModel(
    private val notificationApi: NotificationApi,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    private val inFlightReadIds = ConcurrentHashMap.newKeySet<Long>()
    private val notificationLoadToken = AtomicLong(0L)
    private val markAllInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun loadNotifications(_profileId: Long?) {
        val requestToken = notificationLoadToken.incrementAndGet()
        viewModelScope.launch {
            if (notificationLoadToken.get() != requestToken) return@launch
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val (listResponse, countResponse) = withContext(ioDispatcher) {
                    notificationApi.getNotifications() to notificationApi.getUnreadCount()
                }
                if (notificationLoadToken.get() != requestToken) return@launch
                if (listResponse.isSuccessful) {
                    val list = listResponse.requireData("Không thể tải danh sách thông báo").content
                        .filter { it.id > 0L }
                    val sortedList = list.sortedByDescending { parseIsoDate(it.createdAt)?.time ?: 0L }
                    var countError: String? = null
                    val unreadCount = if (countResponse.isSuccessful) {
                        runCatching {
                            countResponse.requireData("Không thể tải số thông báo chưa đọc")
                                .count
                                .coerceAtMost(Int.MAX_VALUE.toLong())
                                .toInt()
                        }.getOrElse { error ->
                            countError = error.userMessage("Không thể tải số thông báo chưa đọc")
                            sortedList.count { notification -> !notification.isRead }
                        }
                    } else {
                        countError = countResponse.errorMessage("Không thể tải số thông báo chưa đọc")
                        sortedList.count { notification -> !notification.isRead }
                    }
                    if (notificationLoadToken.get() != requestToken) return@launch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            notifications = sortedList,
                            unreadCount = unreadCount,
                            groupedNotifications = groupNotifications(sortedList),
                            error = countError
                        )
                    }
                } else {
                    if (notificationLoadToken.get() != requestToken) return@launch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = listResponse.errorMessage("Không thể tải danh sách thông báo")
                        )
                    }
                }
            } catch (e: Exception) {
                if (notificationLoadToken.get() == requestToken) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = e.userMessage("Lỗi kết nối mạng")
                        )
                    }
                }
            }
        }
    }

    fun markAsRead(notificationId: Long) {
        if (notificationId <= 0L) {
            _uiState.update { it.copy(error = INVALID_NOTIFICATION_ID_MESSAGE) }
            return
        }
        val target = _uiState.value.notifications.firstOrNull { it.id == notificationId } ?: return
        if (target.isRead || !inFlightReadIds.add(notificationId)) {
            return
        }
        val requestToken = notificationLoadToken.get()

        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null) }
            try {
                val response = withContext(ioDispatcher) {
                    notificationApi.markAsRead(notificationId)
                }
                if (notificationLoadToken.get() != requestToken) return@launch
                if (response.isSuccessful) {
                    response.requireData("Không thể đánh dấu thông báo đã đọc")
                    val countResponse = withContext(ioDispatcher) {
                        notificationApi.getUnreadCount()
                    }
                    if (notificationLoadToken.get() != requestToken) return@launch
                    val fallbackCount = (_uiState.value.unreadCount - 1).coerceAtLeast(0)
                    updateNotificationReadState(
                        notificationId = notificationId,
                        unreadCount = if (countResponse.isSuccessful) {
                            runCatching {
                                countResponse.requireData("Không thể tải số thông báo chưa đọc")
                                    .count
                                    .coerceAtMost(Int.MAX_VALUE.toLong())
                                    .toInt()
                            }.getOrDefault(fallbackCount)
                        } else {
                            fallbackCount
                        }
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            isActionLoading = false,
                            error = response.errorMessage("Không thể đánh dấu thông báo đã đọc")
                        )
                    }
                }
            } catch (e: Exception) {
                if (notificationLoadToken.get() == requestToken) {
                    _uiState.update {
                        it.copy(
                            isActionLoading = false,
                            error = e.userMessage("Lỗi kết nối mạng")
                        )
                    }
                }
            } finally {
                inFlightReadIds.remove(notificationId)
                clearActionLoadingIfIdle()
            }
        }
    }
    fun markAllAsRead() {
        val unreadNotifications = _uiState.value.notifications.filter { !it.isRead }
        if (unreadNotifications.isEmpty() || !markAllInFlight.compareAndSet(false, true)) {
            return
        }
        val requestToken = notificationLoadToken.get()

        viewModelScope.launch {
            var previousState: NotificationsUiState? = null
            try {
                if (notificationLoadToken.get() != requestToken) return@launch
                previousState = _uiState.value
                val updatedList = previousState.notifications.map { it.copy(isRead = true) }
                applyNotificationList(updatedList, unreadCount = 0, isActionLoading = true, error = null)

                val response = withContext(ioDispatcher) {
                    notificationApi.markAllAsRead()
                }
                if (notificationLoadToken.get() != requestToken) return@launch
                if (response.isSuccessful) {
                    response.requireSuccess("Không thể đánh dấu tất cả thông báo đã đọc")
                    applyNotificationList(updatedList, unreadCount = 0, isActionLoading = false, error = null)
                } else {
                    _uiState.value = previousState.copy(
                        isActionLoading = false,
                        error = response.errorMessage("Không thể đánh dấu tất cả thông báo đã đọc")
                    )
                }
            } catch (e: Exception) {
                if (notificationLoadToken.get() == requestToken) {
                    val rollbackState = previousState
                    _uiState.value = (rollbackState ?: _uiState.value).copy(
                        isActionLoading = false,
                        error = e.userMessage("Lỗi kết nối mạng")
                    )
                }
            } finally {
                markAllInFlight.set(false)
                clearActionLoadingIfIdle()
            }
        }
    }
    private fun clearActionLoadingIfIdle() {
        if (inFlightReadIds.isEmpty() && !markAllInFlight.get()) {
            _uiState.update { state ->
                if (state.isActionLoading) state.copy(isActionLoading = false) else state
            }
        }
    }
    private fun updateNotificationReadState(notificationId: Long, unreadCount: Int?) {
        val updatedList = _uiState.value.notifications.map { item ->
            if (item.id == notificationId) item.copy(isRead = true) else item
        }
        applyNotificationList(
            list = updatedList,
            unreadCount = unreadCount ?: updatedList.count { notification -> !notification.isRead },
            isActionLoading = false,
            error = null
        )
    }

    private fun applyNotificationList(
        list: List<NotificationItem>,
        unreadCount: Int = list.count { notification -> !notification.isRead },
        isActionLoading: Boolean = _uiState.value.isActionLoading,
        error: String?
    ) {
        _uiState.update {
            it.copy(
                notifications = list,
                unreadCount = unreadCount,
                groupedNotifications = groupNotifications(list),
                isActionLoading = isActionLoading,
                error = error
            )
        }
    }

    private fun groupNotifications(list: List<NotificationItem>): Map<String, List<NotificationItem>> {
        val todayList = mutableListOf<NotificationItem>()
        val yesterdayList = mutableListOf<NotificationItem>()
        val thisWeekList = mutableListOf<NotificationItem>()
        val olderList = mutableListOf<NotificationItem>()

        val todayCal = Calendar.getInstance()
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DATE, -1) }
        val startOfWeekCal = Calendar.getInstance().apply { add(Calendar.DATE, -7) }

        for (item in list) {
            val date = parseIsoDate(item.createdAt)
            if (date == null) {
                olderList.add(item)
                continue
            }

            val itemCal = Calendar.getInstance().apply { time = date }
            val isToday = itemCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                itemCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
            val isYesterday = itemCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
                itemCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)
            val isThisWeek = itemCal.after(startOfWeekCal) && !isToday && !isYesterday

            when {
                isToday -> todayList.add(item)
                isYesterday -> yesterdayList.add(item)
                isThisWeek -> thisWeekList.add(item)
                else -> olderList.add(item)
            }
        }

        return LinkedHashMap<String, List<NotificationItem>>().apply {
            if (todayList.isNotEmpty()) put("today", todayList)
            if (yesterdayList.isNotEmpty()) put("yesterday", yesterdayList)
            if (thisWeekList.isNotEmpty()) put("this_week", thisWeekList)
            if (olderList.isNotEmpty()) put("older", olderList)
        }
    }
}

internal fun parseIsoDate(value: String?): Date? {
    if (value.isNullOrBlank()) {
        return null
    }

    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS",
        "yyyy-MM-dd'T'HH:mm:ss"
    )

    for (pattern in patterns) {
        try {
            return SimpleDateFormat(pattern, Locale.getDefault()).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(value)
        } catch (_: Exception) {
            // Try the next backend timestamp shape.
        }
    }
    return null
}

class NotificationsCenterViewModelFactory(
    private val notificationApi: NotificationApi
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NotificationsCenterViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return NotificationsCenterViewModel(notificationApi) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
