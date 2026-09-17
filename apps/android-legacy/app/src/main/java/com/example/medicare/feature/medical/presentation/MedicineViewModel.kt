package com.example.medicare.feature.medical.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.requireList
import com.example.medicare.core.data.network.requireSuccess
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.medical.data.remote.CabinetMedicineResponse
import com.example.medicare.feature.medical.data.remote.CheckInRequest
import com.example.medicare.feature.medical.data.remote.CreateCabinetMedicineRequest
import com.example.medicare.feature.medical.data.remote.CreateCabinetRequest
import com.example.medicare.feature.medical.data.remote.CreateMedicationScheduleRequest
import com.example.medicare.feature.medical.data.remote.MedicationLogResponse
import com.example.medicare.feature.medical.data.remote.MedicationScheduleResponse
import com.example.medicare.feature.medical.data.remote.MedicineApi
import com.example.medicare.feature.medical.data.remote.MedicineUnit
import com.example.medicare.feature.medical.data.remote.UpdateCabinetMedicineRequest
import com.example.medicare.feature.medical.data.remote.ParseOcrRequest
import com.example.medicare.feature.medical.data.remote.ParsedMedicationDto
import java.time.Instant
import java.util.UUID
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private class MedicineActionException(message: String) : RuntimeException(message)

private const val INVALID_MEDICATION_LOG_MESSAGE = "Lịch thuốc không hợp lệ"
private const val OCR_IN_PROGRESS_MESSAGE = "Yêu cầu phân tích OCR khác đang được xử lý"
private const val CABINET_CONTEXT_CHANGED_MESSAGE = "Tủ thuốc đã thay đổi, vui lòng tải lại trước khi thao tác"
private const val INVALID_PROFILE_ID_MESSAGE = "Hồ sơ sức khỏe không hợp lệ"
private const val INVALID_SCHEDULE_ID_MESSAGE = "Lịch thuốc không hợp lệ"
private const val INVALID_MEDICINE_ID_MESSAGE = "Thuốc không hợp lệ"
private const val CABINET_PAGE_SIZE = 50
private const val MAX_CABINET_PAGE_REQUESTS = 1000

sealed class CabinetState {
    data object Loading : CabinetState()
    data class Success(
        val cabinetId: Long,
        val medicines: List<CabinetMedicineResponse>,
        val familyId: String? = null,
        val refreshError: String? = null
    ) : CabinetState()

    data class Error(val message: String) : CabinetState()
}

data class DoseSection(
    val session: String,
    val label: String,
    val items: List<MedicationLogResponse>
)

sealed class ScheduleState {
    data object Loading : ScheduleState()
    data class Success(
        val profileName: String,
        val sections: List<DoseSection>,
        val takenCount: Int,
        val totalCount: Int
    ) : ScheduleState()

    data class Error(val message: String) : ScheduleState()
    data object Empty : ScheduleState()
}

class MedicineViewModel(
    private val medicineApi: MedicineApi,
    private val secureSessionManager: SecureSessionManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val fetchCabinetGeneration = AtomicLong(0L)
    private val fetchScheduleGeneration = AtomicLong(0L)
    private val fetchScheduleListGeneration = AtomicLong(0L)
    private val actionInFlight = AtomicBoolean(false)

    private val _cabinetState = MutableStateFlow<CabinetState>(CabinetState.Loading)
    val cabinetState: StateFlow<CabinetState> = _cabinetState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow("Tất cả")
    val selectedFilter: StateFlow<String> = _selectedFilter.asStateFlow()

    private val _scheduleState = MutableStateFlow<ScheduleState>(ScheduleState.Loading)
    val scheduleState: StateFlow<ScheduleState> = _scheduleState.asStateFlow()

    private val _schedules = MutableStateFlow<List<MedicationScheduleResponse>>(emptyList())
    val schedules: StateFlow<List<MedicationScheduleResponse>> = _schedules.asStateFlow()

    private val _isActionLoading = MutableStateFlow(false)
    val isActionLoading: StateFlow<Boolean> = _isActionLoading.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var currentScheduleProfileId: Long? = null
    private var currentScheduleListProfileId: Long? = null
    private val toggleMutex = Mutex()

    private fun beginAction(): Boolean {
        if (!actionInFlight.compareAndSet(false, true)) return false
        _isActionLoading.value = true
        return true
    }

    private fun endAction() {
        actionInFlight.set(false)
        _isActionLoading.value = false
    }

    init {
        viewModelScope.launch {
            secureSessionManager.familyIdFlow.collect { familyId ->
                if (familyId != null) {
                    fetchCabinet(familyId)
                }
            }
        }
    }

    fun fetchCabinet(familyId: String? = null) {
        val requestId = fetchCabinetGeneration.incrementAndGet()
        viewModelScope.launch(ioDispatcher) {
            if (fetchCabinetGeneration.get() != requestId) return@launch
            val fid = familyId ?: secureSessionManager.familyIdFlow.value ?: run {
                if (fetchCabinetGeneration.get() == requestId) {
                    _cabinetState.value = CabinetState.Error("Chưa chọn gia đình")
                }
                return@launch
            }
            val currentSuccess = _cabinetState.value as? CabinetState.Success
            if (currentSuccess == null || currentSuccess.familyId != fid) {
                _cabinetState.value = CabinetState.Loading
            }
            try {
                val response = medicineApi.getCabinet(fid)
                if (fetchCabinetGeneration.get() != requestId) return@launch
                if (response.isSuccessful) {
                    val cabinet = response.requireData("Không thể tải tủ thuốc")
                    val medicines = if (cabinet.id > 0L) {
                        fetchAllCabinetMedicinePages(cabinet.id) {
                            fetchCabinetGeneration.get() != requestId
                        } ?: return@launch
                    } else {
                        cabinet.medicines
                    }
                    if (fetchCabinetGeneration.get() == requestId) {
                        _cabinetState.value = CabinetState.Success(
                            cabinetId = cabinet.id,
                            medicines = medicines,
                            familyId = fid
                        )
                    }
                } else if (response.code() == 404) {
                    if (fetchCabinetGeneration.get() == requestId) {
                        _cabinetState.value = CabinetState.Success(
                            cabinetId = 0,
                            medicines = emptyList(),
                            familyId = fid
                        )
                    }
                } else {
                    if (fetchCabinetGeneration.get() == requestId) {
                        val message = "Không thể tải tủ thuốc"
                        _cabinetState.value = currentSuccess?.takeIf { it.familyId == fid }
                            ?.copy(refreshError = message)
                            ?: CabinetState.Error(message)
                    }
                }
            } catch (e: Exception) {
                if (fetchCabinetGeneration.get() == requestId) {
                    val message = e.userMessage("Lỗi kết nối")
                    _cabinetState.value = currentSuccess?.takeIf { it.familyId == fid }
                        ?.copy(refreshError = message)
                        ?: CabinetState.Error(message)
                }
            }
        }
    }

    private suspend fun fetchAllCabinetMedicinePages(
        cabinetId: Long,
        shouldStop: () -> Boolean
    ): List<CabinetMedicineResponse>? {
        val medicines = mutableListOf<CabinetMedicineResponse>()
        var requestedPage = 0

        repeat(MAX_CABINET_PAGE_REQUESTS) {
            if (shouldStop()) return null
            val page = medicineApi.getCabinetMedicinesPage(
                cabinetId,
                status = "all",
                page = requestedPage,
                size = CABINET_PAGE_SIZE
            ).requireData("Không thể tải danh sách thuốc")
            medicines += page.content
            if (page.last) return medicines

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

    fun addMedicine(
        name: String,
        quantity: Double,
        unit: String,
        inventoryUnit: MedicineUnit? = null,
        expiryDate: String?,
        notes: String? = null,
        idempotencyKey: String? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!beginAction()) return
        viewModelScope.launch(ioDispatcher) {
            lateinit var completion: () -> Unit
            try {
                val currentState = _cabinetState.value as? CabinetState.Success
                    ?: throw MedicineActionException("Không thể lấy thông tin tủ thuốc hiện tại")
                val activeFamilyId = secureSessionManager.familyIdFlow.value
                    ?: throw MedicineActionException("Chưa chọn gia đình")
                if (currentState.familyId != activeFamilyId) {
                    fetchCabinet(activeFamilyId)
                    throw MedicineActionException(CABINET_CONTEXT_CHANGED_MESSAGE)
                }
                var cabinetId = currentState.cabinetId
                if (cabinetId == 0L) {
                    val familyIdLong = currentState.familyId.toLongOrNull()
                        ?: throw MedicineActionException("Mã gia đình không hợp lệ")
                    val createResponse = medicineApi.createCabinet(
                        CreateCabinetRequest(familyId = familyIdLong, name = "Tủ thuốc gia đình")
                    )
                    cabinetId = createResponse.requireData(
                        fallback = "Không thể tạo tủ thuốc mới",
                        missingDataMessage = "Không thể tạo tủ thuốc mới"
                    ).id
                    _cabinetState.value = CabinetState.Success(
                        cabinetId = cabinetId,
                        medicines = currentState.medicines,
                        familyId = currentState.familyId
                    )
                }
                val response = medicineApi.addMedicineToCabinet(
                    cabinetId,
                    CreateCabinetMedicineRequest(
                        medicineName = name,
                        quantity = quantity,
                        unit = unit,
                        inventoryUnit = inventoryUnit,
                        expiryDate = expiryDate?.ifBlank { null },
                        notes = notes?.ifBlank { null }
                    ),
                    idempotencyKey
                )
                if (response.isSuccessful) {
                    response.requireData("Thêm thuốc thất bại", "Không nhận được thuốc đã thêm")
                    fetchCabinet()
                    completion = onSuccess
                } else {
                    val errorMsg = response.errorMessage("Thêm thuốc thất bại")
                    completion = { onError(errorMsg) }
                }
            } catch (e: Exception) {
                val errorMsg = if (e is MedicineActionException) {
                    e.message ?: "Không thể cập nhật tủ thuốc"
                } else {
                    e.userMessage("Lỗi kết nối mạng")
                }
                completion = { onError(errorMsg) }
            } finally {
                endAction()
            }
            withContext(Dispatchers.Main) {
                completion()
            }
        }
    }

    fun addMedicine(
        name: String,
        quantity: Int,
        unit: String,
        expiryDate: String?,
        notes: String? = null,
        idempotencyKey: String? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        addMedicine(
            name = name,
            quantity = quantity.toDouble(),
            unit = unit,
            inventoryUnit = null,
            expiryDate = expiryDate,
            notes = notes,
            idempotencyKey = idempotencyKey,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun updateMedicineQuantity(medicineId: Long, newQuantity: Double) {
        if (medicineId <= 0L) {
            _actionMessage.value = INVALID_MEDICINE_ID_MESSAGE
            return
        }
        if (!beginAction()) return
        viewModelScope.launch(ioDispatcher) {
            try {
                val activeCabinet = cabinetStateForActiveFamily() ?: return@launch
                val cabinetId = activeCabinet.cabinetId
                val response = medicineApi.updateCabinetMedicine(
                    cabinetId,
                    medicineId,
                    UpdateCabinetMedicineRequest(quantity = newQuantity)
                )
                response.requireData("Không thể cập nhật số lượng thuốc")
                fetchCabinet()
            } catch (e: Exception) {
                _actionMessage.value = e.userMessage("Không thể cập nhật số lượng thuốc")
            } finally {
                endAction()
            }
        }
    }

    fun updateMedicineQuantity(medicineId: Long, newQuantity: Int) {
        updateMedicineQuantity(medicineId, newQuantity.toDouble())
    }

    fun deleteMedicine(medicineId: Long) {
        if (medicineId <= 0L) {
            _actionMessage.value = INVALID_MEDICINE_ID_MESSAGE
            return
        }
        if (!beginAction()) return
        viewModelScope.launch(ioDispatcher) {
            try {
                val activeCabinet = cabinetStateForActiveFamily() ?: return@launch
                val cabinetId = activeCabinet.cabinetId
                val response = medicineApi.deleteCabinetMedicine(cabinetId, medicineId)
                response.requireSuccess("Không thể xóa thuốc")
                fetchCabinet()
            } catch (e: Exception) {
                _actionMessage.value = e.userMessage("Không thể xóa thuốc")
            } finally {
                endAction()
            }
        }
    }

    private fun cabinetStateForActiveFamily(): CabinetState.Success? {
        val state = cabinetState.value as? CabinetState.Success
        val activeFamilyId = secureSessionManager.familyIdFlow.value
        if (state == null || state.cabinetId <= 0L || state.familyId != activeFamilyId) {
            _actionMessage.value = CABINET_CONTEXT_CHANGED_MESSAGE
            return null
        }
        return state
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: String) {
        _selectedFilter.value = filter
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun filteredMedicines(): List<CabinetMedicineResponse> {
        val all = (cabinetState.value as? CabinetState.Success)?.medicines ?: return emptyList()
        val query = _searchQuery.value
        var result = if (query.isBlank()) {
            all
        } else {
            all.filter { it.medicineName.contains(query, ignoreCase = true) }
        }
        result = when (_selectedFilter.value) {
            "Sắp hết hạn" -> result.filter { it.isExpiring }
            "Hết hàng" -> result.filter { it.quantity <= 0.0 }
            "Hết hạn" -> result.filter { it.isExpired }
            else -> result
        }
        return result
    }

    fun fetchTodaySchedule(profileId: Long) {
        val requestId = fetchScheduleGeneration.incrementAndGet()
        if (profileId <= 0L) {
            currentScheduleProfileId = null
            _scheduleState.value = ScheduleState.Error(INVALID_PROFILE_ID_MESSAGE)
            return
        }
        currentScheduleProfileId = profileId
        viewModelScope.launch(ioDispatcher) {
            fetchTodayScheduleInternal(profileId, showLoading = true, requestId = requestId)
        }
    }

    private suspend fun fetchTodayScheduleInternal(
        profileId: Long,
        showLoading: Boolean = false,
        requestId: Long = fetchScheduleGeneration.get()
    ) {
        if (fetchScheduleGeneration.get() != requestId || currentScheduleProfileId != profileId) return
        if (showLoading) {
            _scheduleState.value = ScheduleState.Loading
        }
        try {
            val response = medicineApi.getTodayLogs(profileId)
            if (fetchScheduleGeneration.get() != requestId || currentScheduleProfileId != profileId) return
            if (response.isSuccessful) {
                val logs = response.requireList("Không thể tải lịch thuốc")
                val validLogs = logs.filter { log ->
                    log.id > 0L && (log.healthProfileId == null || log.healthProfileId == profileId)
                }
                if (validLogs.isEmpty()) {
                    _scheduleState.value = ScheduleState.Empty
                    return
                }
                val sortedLogs = validLogs.sortedBy { parseScheduledLocalTime(it.scheduledTime) ?: LocalTime.MAX }
                _scheduleState.value = ScheduleState.Success(
                    profileName = "Hôm nay",
                    sections = groupIntoSessions(sortedLogs),
                    takenCount = sortedLogs.count { it.status == "TAKEN" },
                    totalCount = sortedLogs.size
                )
            } else {
                _scheduleState.value = ScheduleState.Error("Không thể tải lịch thuốc")
            }
        } catch (e: Exception) {
            _scheduleState.value = ScheduleState.Error(e.userMessage("Lỗi kết nối"))
        }
    }

    private fun groupIntoSessions(logs: List<MedicationLogResponse>): List<DoseSection> {
        val morning = mutableListOf<MedicationLogResponse>()
        val noon = mutableListOf<MedicationLogResponse>()
        val evening = mutableListOf<MedicationLogResponse>()
        val unscheduled = mutableListOf<MedicationLogResponse>()

        logs.forEach { log ->
            val time = parseScheduledLocalTime(log.scheduledTime)
            when {
                time == null -> unscheduled.add(log)
                time.hour < 12 -> morning.add(log)
                time.hour < 17 -> noon.add(log)
                else -> evening.add(log)
            }
        }
        return buildList {
            if (morning.isNotEmpty()) add(DoseSection("MORNING", "Buổi sáng", morning))
            if (noon.isNotEmpty()) add(DoseSection("NOON", "Buổi trưa", noon))
            if (evening.isNotEmpty()) add(DoseSection("EVENING", "Buổi tối", evening))
            if (unscheduled.isNotEmpty()) add(DoseSection("UNSCHEDULED", "Chưa xác định", unscheduled))
        }
    }

    internal fun parseScheduledLocalTime(value: String): LocalTime? {
        val raw = value.trim()
        if (raw.isEmpty()) return null

        runCatching { return OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalTime() }
        runCatching { return Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalTime() }
        runCatching { return LocalDateTime.parse(raw).toLocalTime() }
        runCatching { return LocalTime.parse(raw, DateTimeFormatter.ofPattern("HH:mm")) }

        val match = Regex("""\b([01]\d|2[0-3]):([0-5]\d)\b""").find(raw)
        return match?.value?.let { LocalTime.parse(it, DateTimeFormatter.ofPattern("HH:mm")) }
    }

    fun toggleDose(logId: Long, currentTaken: Boolean, targetProfileId: Long? = null) {
        viewModelScope.launch(ioDispatcher) {
            toggleMutex.withLock {
                val current = _scheduleState.value as? ScheduleState.Success ?: return@withLock
                if (logId <= 0L || current.sections.none { section -> section.items.any { item -> item.id == logId } }) {
                    _actionMessage.value = INVALID_MEDICATION_LOG_MESSAGE
                    return@withLock
                }
                _scheduleState.value = current.copy(
                    sections = current.sections.map { section ->
                        section.copy(
                            items = section.items.map { item ->
                                if (item.id == logId) {
                                    item.copy(status = if (!currentTaken) "TAKEN" else "PENDING")
                                } else {
                                    item
                                }
                            }
                        )
                    },
                    takenCount = if (!currentTaken) current.takenCount + 1 else current.takenCount - 1
                )
                try {
                    val response = medicineApi.checkInDose(
                        logId,
                        CheckInRequest(status = if (!currentTaken) "TAKEN" else "PENDING")
                    )
                    response.requireSuccess("Không thể cập nhật trạng thái uống thuốc")
                } catch (_: Exception) {
                    val profileId = targetProfileId?.takeIf { it > 0L }
                        ?: currentScheduleProfileId
                    if (profileId != null && profileId > 0L) {
                        fetchTodayScheduleInternal(profileId, showLoading = false)
                    } else {
                        _scheduleState.value = current
                    }
                }
            }
        }
    }

    fun fetchSchedules(profileId: Long) {
        if (profileId <= 0L) {
            _actionMessage.value = INVALID_PROFILE_ID_MESSAGE
            return
        }
        currentScheduleListProfileId = profileId
        val requestId = fetchScheduleListGeneration.incrementAndGet()
        viewModelScope.launch(ioDispatcher) {
            if (fetchScheduleListGeneration.get() != requestId || currentScheduleListProfileId != profileId) return@launch
            try {
                val response = medicineApi.getMedicationSchedules(profileId)
                if (fetchScheduleListGeneration.get() != requestId || currentScheduleListProfileId != profileId) return@launch
                if (response.isSuccessful) {
                    _schedules.value = response.requireData("Không thể tải lịch thuốc").content.filter { schedule ->
                        schedule.id > 0L && (schedule.healthProfileId == null || schedule.healthProfileId == profileId)
                    }
                }
            } catch (e: Exception) {
                if (fetchScheduleListGeneration.get() == requestId && currentScheduleListProfileId == profileId) {
                    _actionMessage.value = e.userMessage("Không thể tải danh sách lịch thuốc")
                }
            }
        }
    }

    fun createSchedule(
        profileId: Long,
        medicineName: String,
        dosage: String,
        doseQuantity: Double? = null,
        doseUnit: MedicineUnit? = null,
        timesPerDay: Int,
        startDate: String,
        endDate: String,
        notes: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (profileId <= 0L) {
            onError(INVALID_PROFILE_ID_MESSAGE)
            return
        }
        if (!beginAction()) return
        viewModelScope.launch(ioDispatcher) {
            try {
                val timeSlots = when (timesPerDay) {
                    1 -> listOf("08:00")
                    2 -> listOf("08:00", "20:00")
                    else -> listOf("08:00", "13:00", "20:00")
                }
                val response = medicineApi.createMedicationSchedule(
                    profileId,
                    CreateMedicationScheduleRequest(
                        medicineName = medicineName,
                        dosage = dosage,
                        doseQuantity = doseQuantity,
                        doseUnit = doseUnit,
                        timesPerDay = timesPerDay,
                        timeSlots = timeSlots,
                        startDate = startDate,
                        endDate = endDate,
                        notes = notes?.ifBlank { null }
                    )
                )
                if (response.isSuccessful) {
                    response.requireData("Không thể tạo lịch thuốc", "Không nhận được lịch thuốc đã tạo")
                    fetchTodaySchedule(profileId)
                    fetchSchedules(profileId)
                    withContext(Dispatchers.Main) {
                        onSuccess()
                    }
                } else {
                    val errorMsg = response.errorMessage("Không thể tạo lịch thuốc")
                    withContext(Dispatchers.Main) {
                        onError(errorMsg)
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.userMessage("Lỗi kết nối")
                withContext(Dispatchers.Main) {
                    onError(errorMsg)
                }
            } finally {
                endAction()
            }
        }
    }

    fun deleteSchedule(scheduleId: Long, profileId: Long? = null) {
        if (scheduleId <= 0L) {
            _actionMessage.value = INVALID_SCHEDULE_ID_MESSAGE
            return
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val deleteResponse = medicineApi.deleteMedicationSchedule(scheduleId)
                deleteResponse.requireSuccess("Không thể xóa lịch thuốc")
                val resolvedProfileId = profileId
                    ?: secureSessionManager.getActiveProfileId()
                    ?: secureSessionManager.getProfileId()
                if (resolvedProfileId != null) {
                    fetchTodaySchedule(resolvedProfileId)
                    fetchSchedules(resolvedProfileId)
                }
            } catch (e: Exception) {
                _actionMessage.value = e.userMessage("Không thể xóa lịch thuốc")
            }
        }
    }

    fun parseOcrText(
        rawText: String,
        consentGiven: Boolean = false,
        onSuccess: (List<ParsedMedicationDto>) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!consentGiven) {
            onError("Bạn cần đồng ý cho phép xử lý dữ liệu y tế bằng AI")
            return
        }
        if (rawText.isBlank()) {
            onError("Nội dung OCR không được để trống")
            return
        }
        if (!beginAction()) {
            onError(OCR_IN_PROGRESS_MESSAGE)
            return
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val response = medicineApi.parseOcrText(ParseOcrRequest(rawText, consentGiven = consentGiven), UUID.randomUUID().toString())
                if (response.isSuccessful) {
                    val data = response.requireData("Không thể phân tích dữ liệu OCR")
                    withContext(Dispatchers.Main) {
                        onSuccess(data)
                    }
                } else {
                    val errorMsg = response.errorMessage("Không thể phân tích dữ liệu OCR")
                    withContext(Dispatchers.Main) {
                        onError(errorMsg)
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.userMessage("Lỗi kết nối mạng")
                withContext(Dispatchers.Main) {
                    onError(errorMsg)
                }
            } finally {
                endAction()
            }
        }
    }
}

class MedicineViewModelFactory(
    private val medicineApi: MedicineApi,
    private val secureSessionManager: SecureSessionManager
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MedicineViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MedicineViewModel(medicineApi, secureSessionManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
