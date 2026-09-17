package com.example.medicare.feature.health.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.health.data.remote.VaccinationApi
import com.example.medicare.feature.health.domain.model.AdministerDoseRequest
import com.example.medicare.feature.health.domain.model.CreateVaccinationRequest
import com.example.medicare.feature.health.domain.model.VaccinationRecordResponse
import com.example.medicare.feature.health.domain.model.UpdateScheduledDoseRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val INVALID_PROFILE_ID_MESSAGE = "Hồ sơ sức khỏe không hợp lệ"
private const val INVALID_DOSE_ID_MESSAGE = "Mũi tiêm không hợp lệ"
private const val VACCINATION_PAGE_SIZE = 50
private const val MAX_VACCINATION_PAGE_REQUESTS = 1000

data class VaccinationDoseUiModel(
    val doseId: Long,
    val recordId: Long,
    val doseNumber: Int,
    val dateGiven: String?,
    val plannedDate: String?,
    val clinicName: String?,
    val notes: String?,
    val status: String
)

data class VaccinationTrackerGroup(
    val recordId: Long,
    val stageLabel: String,
    val description: String,
    val vaccinations: List<VaccinationDoseUiModel>
)

data class VaccinationUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val vaccinationGroups: List<VaccinationTrackerGroup> = emptyList(),
    val isSubmitting: Boolean = false,
    val submitSuccess: Boolean = false,
    val profileId: Long? = null
)

class VaccinationViewModel(
    private val vaccinationApi: VaccinationApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(VaccinationUiState())
    val uiState: StateFlow<VaccinationUiState> = _uiState.asStateFlow()

    private var currentLoadRequestId: Long = 0L

    fun loadVaccinations(profileId: Long) {
        val requestId = ++currentLoadRequestId
        if (profileId <= 0L) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = INVALID_PROFILE_ID_MESSAGE,
                    profileId = null,
                    vaccinationGroups = emptyList(),
                    submitSuccess = false
                )
            }
            return
        }
        viewModelScope.launch {
            if (requestId != currentLoadRequestId) return@launch
            _uiState.update { current ->
                current.copy(
                    isLoading = true,
                    error = null,
                    profileId = profileId,
                    vaccinationGroups = if (current.profileId != profileId) emptyList() else current.vaccinationGroups
                )
            }
            try {
                val records = fetchAllVaccinationPages(profileId) {
                    requestId != currentLoadRequestId
                } ?: return@launch
                _uiState.update { current ->
                    if (requestId != currentLoadRequestId) current
                    else current.copy(
                        isLoading = false,
                        profileId = profileId,
                        vaccinationGroups = records.filter { it.id > 0L && it.healthProfileId == profileId }.toTrackerGroups()
                    )
                }
            } catch (e: Exception) {
                if (requestId != currentLoadRequestId) return@launch
                _uiState.update { current ->
                    if (requestId != currentLoadRequestId) current
                    else current.copy(
                        isLoading = false,
                        error = e.userMessage("Lỗi kết nối mạng"),
                        vaccinationGroups = emptyList()
                    )
                }
            }
        }
    }

    private suspend fun fetchAllVaccinationPages(
        profileId: Long,
        shouldStop: () -> Boolean
    ): List<VaccinationRecordResponse>? {
        val records = mutableListOf<VaccinationRecordResponse>()
        var requestedPage = 0

        repeat(MAX_VACCINATION_PAGE_REQUESTS) {
            if (shouldStop()) return null
            val page = vaccinationApi.getVaccinationsPage(
                profileId,
                page = requestedPage,
                size = VACCINATION_PAGE_SIZE
            ).requireData("Không thể tải dữ liệu tiêm chủng")
            records += page.content
            if (page.last) return records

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

    fun createVaccinationPlan(profileId: Long, request: CreateVaccinationRequest, onSuccess: () -> Unit) {
        if (profileId <= 0L) {
            _uiState.update { it.copy(error = INVALID_PROFILE_ID_MESSAGE) }
            return
        }
        var acquired = false
        _uiState.update { current ->
            if (current.isSubmitting) {
                current
            } else {
                acquired = true
                current.copy(isSubmitting = true, error = null, submitSuccess = false)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                val response = vaccinationApi.createVaccinationPlan(profileId, request)
                if (response.isSuccessful) {
                    val record = response.requireData("Không thể tạo lịch tiêm")
                    _uiState.update {
                        if (!isCurrentProfile(it, profileId)) it.copy(isSubmitting = false)
                        else it.copy(
                            isSubmitting = false,
                            submitSuccess = true,
                            profileId = profileId,
                            vaccinationGroups = it.vaccinationGroups.upsert(record)
                        )
                    }
                    if (_uiState.value.profileId == profileId) onSuccess()
                } else {
                    _uiState.update { current ->
                        if (!isCurrentProfile(current, profileId)) current.copy(isSubmitting = false)
                        else current.copy(isSubmitting = false, error = response.errorMessage("Không thể tạo lịch tiêm"))
                    }
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    if (!isCurrentProfile(current, profileId)) current.copy(isSubmitting = false)
                    else current.copy(isSubmitting = false, error = e.userMessage("Lỗi kết nối mạng"))
                }
            }
        }
    }

    fun administerDose(doseId: Long, request: AdministerDoseRequest, onSuccess: () -> Unit) {
        if (doseId <= 0L) {
            _uiState.update { it.copy(error = INVALID_DOSE_ID_MESSAGE) }
            return
        }
        val actionProfileId = _uiState.value.profileId
        var acquired = false
        _uiState.update { current ->
            if (current.isSubmitting) {
                current
            } else {
                acquired = true
                current.copy(isSubmitting = true, error = null, submitSuccess = false)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                val response = vaccinationApi.administerDose(doseId, request)
                if (response.isSuccessful) {
                    val record = response.requireData("Không thể cập nhật mũi tiêm")
                    _uiState.update {
                        if (!isCurrentProfile(it, record.healthProfileId)) it.copy(isSubmitting = false)
                        else it.copy(
                            isSubmitting = false,
                            submitSuccess = true,
                            vaccinationGroups = it.vaccinationGroups.upsert(record)
                        )
                    }
                    if (_uiState.value.profileId == null || _uiState.value.profileId == record.healthProfileId) onSuccess()
                } else {
                    _uiState.update { current ->
                        if (actionProfileId != null && current.profileId != actionProfileId) current.copy(isSubmitting = false)
                        else current.copy(isSubmitting = false, error = response.errorMessage("Không thể cập nhật mũi tiêm"))
                    }
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    if (actionProfileId != null && current.profileId != actionProfileId) current.copy(isSubmitting = false)
                    else current.copy(isSubmitting = false, error = e.userMessage("Lỗi kết nối mạng"))
                }
            }
        }
    }

    fun updateScheduledDose(doseId: Long, request: UpdateScheduledDoseRequest, onSuccess: () -> Unit) {
        if (doseId <= 0L) {
            _uiState.update { it.copy(error = INVALID_DOSE_ID_MESSAGE) }
            return
        }
        val actionProfileId = _uiState.value.profileId
        var acquired = false
        _uiState.update { current ->
            if (current.isSubmitting) {
                current
            } else {
                acquired = true
                current.copy(isSubmitting = true, error = null, submitSuccess = false)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                val response = vaccinationApi.updateScheduledDose(doseId, request)
                if (response.isSuccessful) {
                    val record = response.requireData("Không thể cập nhật lịch tiêm")
                    _uiState.update {
                        if (!isCurrentProfile(it, record.healthProfileId)) it.copy(isSubmitting = false)
                        else it.copy(
                            isSubmitting = false,
                            submitSuccess = true,
                            vaccinationGroups = it.vaccinationGroups.upsert(record)
                        )
                    }
                    if (_uiState.value.profileId == null || _uiState.value.profileId == record.healthProfileId) onSuccess()
                } else {
                    _uiState.update { current ->
                        if (actionProfileId != null && current.profileId != actionProfileId) current.copy(isSubmitting = false)
                        else current.copy(isSubmitting = false, error = response.errorMessage("Không thể cập nhật lịch tiêm"))
                    }
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    if (actionProfileId != null && current.profileId != actionProfileId) current.copy(isSubmitting = false)
                    else current.copy(isSubmitting = false, error = e.userMessage("Lỗi kết nối mạng"))
                }
            }
        }
    }

    fun resetSubmitState() {
        _uiState.update { it.copy(submitSuccess = false, error = null) }
    }

    private fun List<VaccinationRecordResponse>.toTrackerGroups(): List<VaccinationTrackerGroup> {
        return map { record -> record.toTrackerGroup() }
    }

    private fun VaccinationRecordResponse.toTrackerGroup(): VaccinationTrackerGroup {
        return VaccinationTrackerGroup(
            recordId = id,
            stageLabel = vaccineName,
            description = "Tổng số $totalDoses mũi",
            vaccinations = doses.map { dose ->
                VaccinationDoseUiModel(
                    doseId = dose.id,
                    recordId = id,
                    doseNumber = dose.doseNumber,
                    dateGiven = dose.dateAdministered,
                    plannedDate = dose.scheduledDate,
                    clinicName = dose.location,
                    notes = dose.notes,
                    status = dose.status
                )
            }
        )
    }

    private fun List<VaccinationTrackerGroup>.upsert(record: VaccinationRecordResponse): List<VaccinationTrackerGroup> {
        val updated = record.toTrackerGroup()
        val current = toMutableList()
        val index = current.indexOfFirst { group ->
            group.recordId == record.id
        }
        if (index >= 0) {
            current[index] = updated
        } else {
            current.add(updated)
        }
        return current
    }

    private fun isCurrentProfile(state: VaccinationUiState, profileId: Long): Boolean =
        state.profileId == null || state.profileId == profileId

}

class VaccinationViewModelFactory(
    private val vaccinationApi: VaccinationApi
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(VaccinationViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return VaccinationViewModel(vaccinationApi) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
