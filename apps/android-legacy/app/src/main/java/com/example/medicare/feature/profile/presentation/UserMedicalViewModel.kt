package com.example.medicare.feature.profile.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.profile.domain.port.MedicalProfileDataSource
import com.example.medicare.feature.health.data.remote.GrowthApi
import com.example.medicare.feature.health.domain.model.GrowthChartPointResponse
import com.example.medicare.feature.health.domain.model.GrowthRecordCreateRequest
import com.example.medicare.feature.health.domain.model.GrowthRecordResponse
import com.example.medicare.model.HealthProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

private const val MAX_FULL_NAME_LENGTH = 100
private const val MAX_RELATIONSHIP_LENGTH = 50
private const val MAX_MEDICAL_TEXT_LENGTH = 2000
private const val MAX_EMERGENCY_NAME_LENGTH = 100
private const val MAX_HEIGHT_FRACTION_DIGITS = 1
private const val MAX_WEIGHT_FRACTION_DIGITS = 2
private const val INVALID_PROFILE_ID_ERROR = "Hồ sơ sức khỏe không hợp lệ"
private val MIN_HEIGHT_CM = BigDecimal("30.0")
private val MAX_HEIGHT_CM = BigDecimal("250.0")
private val MIN_WEIGHT_KG = BigDecimal("1.0")
private val MAX_WEIGHT_KG = BigDecimal("150.0")
private val EMERGENCY_PHONE_PATTERN = Regex("^$|^(?=.*[0-9])\\+?[0-9\\s\\-\\(\\)]{7,20}$")
private const val GROWTH_RECORD_PAGE_SIZE = 50
private const val GROWTH_CHART_PAGE_SIZE = 100
private const val MAX_GROWTH_PAGE_REQUESTS = 1000

data class UserMedicalUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isGrowthLoading: Boolean = false,
    val isGrowthSaving: Boolean = false,
    val profileData: HealthProfile? = null,
    val growthRecords: List<GrowthRecordResponse> = emptyList(),
    val growthChart: List<GrowthChartPointResponse> = emptyList(),
    val growthRecordDate: String = LocalDate.now(BUSINESS_ZONE).toString(),
    val growthWeight: String = "",
    val growthHeight: String = "",
    val growthHeadCircumference: String = "",
    val growthNotes: String = "",
    val growthError: String? = null,
    val fullName: String = "",
    val relationship: String = "",
    val birthday: String? = null,
    val gender: String? = null,
    val bloodType: String = "UNKNOWN",
    val allergies: String = "",
    val height: String = "",
    val weight: String = "",
    val chronicDiseases: String = "",
    val emergencyName: String = "",
    val emergencyPhone: String = "",
    val profileLoadError: String? = null,
    val error: String? = null,
    val successMessage: String? = null
)

class UserMedicalViewModel(
    private val repository: MedicalProfileDataSource,
    private val growthApi: GrowthApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(UserMedicalUiState())
    val uiState: StateFlow<UserMedicalUiState> = _uiState.asStateFlow()

    private val isSavingMedical = AtomicBoolean(false)
    private val isSavingGrowth = AtomicBoolean(false)
    private val profileRequestToken = java.util.concurrent.atomic.AtomicLong(0L)
    private val growthRequestToken = java.util.concurrent.atomic.AtomicLong(0L)

    @Volatile
    private var currentProfileId: Long? = null

    fun loadProfile(
        profileId: Long,
        clearSuccessMessage: Boolean = true,
        isRefresh: Boolean = false
    ) {
        if (profileId <= 0L) {
            profileRequestToken.incrementAndGet()
            growthRequestToken.incrementAndGet()
            currentProfileId = null
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isGrowthLoading = false,
                    profileData = null,
                    growthRecords = emptyList(),
                    growthChart = emptyList(),
                    profileLoadError = INVALID_PROFILE_ID_ERROR,
                    growthError = INVALID_PROFILE_ID_ERROR,
                    error = INVALID_PROFILE_ID_ERROR
                )
            }
            return
        }
        val requestToken = profileRequestToken.incrementAndGet()
        val isProfileChanged = currentProfileId != profileId
        currentProfileId = profileId
        if (isProfileChanged) {
            growthRequestToken.incrementAndGet()
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = if (isRefresh) false else true,
                    profileLoadError = null,
                    error = null,
                    successMessage = if (clearSuccessMessage) null else it.successMessage,
                    profileData = if (isProfileChanged) null else it.profileData,
                    growthRecords = if (isProfileChanged) emptyList() else it.growthRecords,
                    growthChart = if (isProfileChanged) emptyList() else it.growthChart,
                    isGrowthLoading = if (isProfileChanged) false else it.isGrowthLoading,
                    isSaving = if (isProfileChanged) false else it.isSaving,
                    isGrowthSaving = if (isProfileChanged) false else it.isGrowthSaving,
                    growthError = if (isProfileChanged) null else it.growthError,
                    growthWeight = if (isProfileChanged) "" else it.growthWeight,
                    growthHeight = if (isProfileChanged) "" else it.growthHeight,
                    growthHeadCircumference = if (isProfileChanged) "" else it.growthHeadCircumference,
                    growthNotes = if (isProfileChanged) "" else it.growthNotes
                )
            }
            val result = repository.getFamilyProfile(profileId)
            if (!isCurrentProfileRequest(requestToken, profileId)) return@launch

            result.onSuccess { profile ->
                if (!isCurrentProfileRequest(requestToken, profileId)) return@onSuccess
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        profileData = profile,
                        profileLoadError = null,
                        fullName = profile.name,
                        relationship = profile.role,
                        birthday = profile.dateOfBirth,
                        gender = profile.gender,
                        bloodType = profile.bloodType ?: "UNKNOWN",
                        allergies = profile.allergies.joinToString(", "),
                        height = profile.height?.toString() ?: "",
                        weight = profile.weight?.toString() ?: "",
                        chronicDiseases = profile.medicalHistory.joinToString("; ") { cond -> cond.name },
                        emergencyName = profile.emergencyContact?.name ?: "",
                        emergencyPhone = profile.emergencyContact?.phone ?: ""
                    )
                }
            }.onFailure { e ->
                if (!isCurrentProfileRequest(requestToken, profileId)) return@onFailure
                val message = e.userMessage("Không thể tải hồ sơ sức khỏe")
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        profileLoadError = message,
                        error = message
                    )
                }
            }
        }
    }

    fun loadGrowthData(profileId: Long) {
        val requestToken = growthRequestToken.incrementAndGet()
        if (profileId <= 0L) {
            _uiState.update {
                it.copy(
                    isGrowthLoading = false,
                    growthRecords = emptyList(),
                    growthChart = emptyList(),
                    growthError = INVALID_PROFILE_ID_ERROR
                )
            }
            return
        }
        viewModelScope.launch {
            if (!isCurrentGrowthRequest(requestToken)) return@launch
            _uiState.update { it.copy(isGrowthLoading = true, growthError = null) }
            try {
                val records = fetchAllGrowthPages(
                    load = { page, size -> growthApi.getGrowthRecordsPage(profileId, page, size) },
                    pageSize = GROWTH_RECORD_PAGE_SIZE,
                    fallback = "Không thể tải dữ liệu tăng trưởng"
                ) { !isCurrentGrowthRequest(requestToken) } ?: return@launch
                val chart = fetchAllGrowthPages(
                    load = { page, size -> growthApi.getGrowthChartPage(profileId, page, size) },
                    pageSize = GROWTH_CHART_PAGE_SIZE,
                    fallback = "Không thể tải biểu đồ tăng trưởng"
                ) { !isCurrentGrowthRequest(requestToken) } ?: return@launch
                if (!isCurrentGrowthRequest(requestToken)) return@launch
                _uiState.update {
                    it.copy(
                        isGrowthLoading = false,
                        growthRecords = records,
                        growthChart = chart,
                        growthError = null
                    )
                }
            } catch (e: Exception) {
                if (!isCurrentGrowthRequest(requestToken)) return@launch
                _uiState.update {
                    it.copy(
                        isGrowthLoading = false,
                        growthError = e.userMessage("Lỗi kết nối khi tải dữ liệu tăng trưởng")
                    )
                }
            }
        }
    }

    private suspend fun <T> fetchAllGrowthPages(
        load: suspend (page: Int, size: Int) -> retrofit2.Response<ApiResponse<PageResponse<T>>>,
        pageSize: Int,
        fallback: String,
        shouldStop: () -> Boolean
    ): List<T>? {
        val allItems = mutableListOf<T>()
        var requestedPage = 0

        repeat(MAX_GROWTH_PAGE_REQUESTS) {
            if (shouldStop()) return null
            val response = load(requestedPage, pageSize).requireData(fallback)
            allItems += response.content
            if (response.last) return allItems

            val nextPage = response.page + 1
            if (
                nextPage <= requestedPage ||
                response.content.isEmpty() ||
                (response.totalPages > 0 && nextPage >= response.totalPages)
            ) {
                throw IllegalStateException("Phản hồi phân trang không hợp lệ")
            }
            requestedPage = nextPage
        }

        throw IllegalStateException("Danh sách phân trang vượt quá giới hạn an toàn")
    }

    private fun isCurrentProfileRequest(requestToken: Long, profileId: Long): Boolean =
        profileRequestToken.get() == requestToken && currentProfileId == profileId

    private fun isCurrentGrowthRequest(requestToken: Long): Boolean =
        growthRequestToken.get() == requestToken

    fun onFullNameChange(value: String) {
        _uiState.update { it.copy(fullName = value) }
    }

    fun onBirthdayChange(value: String) {
        _uiState.update { it.copy(birthday = value) }
    }

    fun onGenderChange(value: String) {
        _uiState.update { it.copy(gender = value) }
    }

    fun onBloodTypeChange(value: String) {
        _uiState.update { it.copy(bloodType = value) }
    }

    fun onAllergiesChange(value: String) {
        _uiState.update { it.copy(allergies = value) }
    }

    fun onHeightChange(value: String) {
        _uiState.update { it.copy(height = value) }
    }

    fun onWeightChange(value: String) {
        _uiState.update { it.copy(weight = value) }
    }

    fun onChronicDiseasesChange(value: String) {
        _uiState.update { it.copy(chronicDiseases = value) }
    }

    fun onEmergencyNameChange(value: String) {
        _uiState.update { it.copy(emergencyName = value) }
    }

    fun onEmergencyPhoneChange(value: String) {
        _uiState.update { it.copy(emergencyPhone = value) }
    }

    fun onGrowthRecordDateChange(value: String) {
        _uiState.update { it.copy(growthRecordDate = value, growthError = null) }
    }

    fun onGrowthWeightChange(value: String) {
        _uiState.update { it.copy(growthWeight = value.filterNumericInput(), growthError = null) }
    }

    fun onGrowthHeightChange(value: String) {
        _uiState.update { it.copy(growthHeight = value.filterNumericInput(), growthError = null) }
    }

    fun onGrowthHeadCircumferenceChange(value: String) {
        _uiState.update { it.copy(growthHeadCircumference = value.filterNumericInput(), growthError = null) }
    }

    fun onGrowthNotesChange(value: String) {
        _uiState.update { it.copy(growthNotes = value.take(MAX_MEDICAL_TEXT_LENGTH), growthError = null) }
    }

    fun saveGrowthRecord(profileId: Long) {
        if (profileId <= 0L) {
            _uiState.update { it.copy(growthError = INVALID_PROFILE_ID_ERROR) }
            return
        }
        if (!isSavingGrowth.compareAndSet(false, true)) {
            return
        }
        if (currentProfileId == null) {
            currentProfileId = profileId
        }
        val requestToken = profileRequestToken.get()
        if (!isCurrentProfileRequest(requestToken, profileId)) {
            isSavingGrowth.set(false)
            return
        }

        val state = _uiState.value
        val recordDate = runCatching { LocalDate.parse(state.growthRecordDate) }.getOrNull()
        val weight = state.growthWeight.toDoubleOrNull()
        val height = state.growthHeight.toDoubleOrNull()
        val headCircumference = state.growthHeadCircumference.toDoubleOrNull()
        val profileBirthDate = state.profileData?.dateOfBirth
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        val validationError = when {
            recordDate == null -> "Vui lòng chọn ngày ghi nhận"
            recordDate.isAfter(LocalDate.now(BUSINESS_ZONE)) -> "Ngày ghi nhận không được ở tương lai"
            profileBirthDate != null && recordDate.isBefore(profileBirthDate) ->
                "Ngày ghi nhận không được trước ngày sinh"
            weight == null -> "Vui lòng nhập cân nặng"
            weight < 1.0 || weight > 150.0 -> "Cân nặng phải trong khoảng 1 - 150 kg"
            state.growthWeight.toBigDecimalOrNull()?.scale()?.let { it > MAX_WEIGHT_FRACTION_DIGITS } == true ->
                "Cân nặng chỉ được tối đa $MAX_WEIGHT_FRACTION_DIGITS chữ số thập phân"
            height == null -> "Vui lòng nhập chiều cao"
            height < 30.0 || height > 250.0 -> "Chiều cao phải trong khoảng 30 - 250 cm"
            state.growthHeight.toBigDecimalOrNull()?.scale()?.let { it > MAX_HEIGHT_FRACTION_DIGITS } == true ->
                "Chiều cao chỉ được tối đa $MAX_HEIGHT_FRACTION_DIGITS chữ số thập phân"
            headCircumference != null && (headCircumference < 20.0 || headCircumference > 70.0) ->
                "Vòng đầu phải trong khoảng 20 - 70 cm"
            state.growthHeadCircumference.toBigDecimalOrNull()?.scale()?.let { it > MAX_HEIGHT_FRACTION_DIGITS } == true ->
                "Vòng đầu chỉ được tối đa $MAX_HEIGHT_FRACTION_DIGITS chữ số thập phân"
            state.growthNotes.length > MAX_MEDICAL_TEXT_LENGTH ->
                "Ghi chú không được vượt quá $MAX_MEDICAL_TEXT_LENGTH ký tự"
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(growthError = validationError) }
            isSavingGrowth.set(false)
            return
        }

        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isGrowthSaving = true, growthError = null, successMessage = null) }
                val response = growthApi.addGrowthRecord(
                    profileId,
                    GrowthRecordCreateRequest(
                        recordDate = state.growthRecordDate,
                        weightKg = weight!!,
                        heightCm = height!!,
                        headCircumferenceCm = headCircumference,
                        notes = state.growthNotes.trim().ifBlank { null }
                    )
                )
                if (response.isSuccessful) {
                    response.requireData("Không thể lưu chỉ số tăng trưởng")
                    if (!isCurrentProfileRequest(requestToken, profileId)) return@launch
                    _uiState.update {
                        it.copy(
                            isGrowthSaving = false,
                            successMessage = "Đã lưu chỉ số tăng trưởng",
                            growthWeight = "",
                            growthHeight = "",
                            growthHeadCircumference = "",
                            growthNotes = "",
                            growthRecordDate = LocalDate.now(BUSINESS_ZONE).toString(),
                            growthError = null
                        )
                    }
                    loadProfile(profileId, clearSuccessMessage = false, isRefresh = true)
                    loadGrowthData(profileId)
                } else {
                    if (!isCurrentProfileRequest(requestToken, profileId)) return@launch
                    _uiState.update {
                        it.copy(
                            isGrowthSaving = false,
                            growthError = response.errorMessage("Không thể lưu chỉ số tăng trưởng")
                        )
                    }
                }
            } catch (e: Exception) {
                if (!isCurrentProfileRequest(requestToken, profileId)) return@launch
                _uiState.update {
                    it.copy(
                        isGrowthSaving = false,
                        growthError = e.userMessage("Lỗi kết nối khi lưu chỉ số tăng trưởng")
                    )
                }
            } finally {
                isSavingGrowth.set(false)
            }
        }
    }

    fun saveMedicalProfile(profileId: Long) {
        if (profileId <= 0L) {
            _uiState.update { it.copy(error = INVALID_PROFILE_ID_ERROR) }
            return
        }
        if (!isSavingMedical.compareAndSet(false, true)) {
            return
        }
        if (currentProfileId == null) {
            currentProfileId = profileId
        }
        val requestToken = profileRequestToken.get()
        if (!isCurrentProfileRequest(requestToken, profileId)) {
            isSavingMedical.set(false)
            return
        }

        val state = _uiState.value
        val heightText = state.height.trim()
        val weightText = state.weight.trim()
        val heightValue = parseDecimal(heightText)
        val weightValue = parseDecimal(weightText)
        val heightD = heightValue?.toDouble()
        val weightD = weightValue?.toDouble()
        val fullName = state.fullName.trim()
        val birthday = state.birthday?.trim().orEmpty()
        val gender = state.gender?.trim().orEmpty()
        val relationship = state.relationship.trim()
        val allergies = state.allergies.trim()
        val chronicDiseases = state.chronicDiseases.trim()
        val emergencyName = state.emergencyName.trim()
        val emergencyPhone = state.emergencyPhone.trim()

        val parsedBirthday = runCatching { LocalDate.parse(birthday) }.getOrNull()

        val validationError = when {
            fullName.isEmpty() || birthday.isEmpty() || gender.isEmpty() ->
                "Vui lòng nhập đầy đủ họ tên, ngày sinh và giới tính"
            fullName.length > MAX_FULL_NAME_LENGTH ->
                "Họ và tên không được vượt quá $MAX_FULL_NAME_LENGTH ký tự"
            relationship.length > MAX_RELATIONSHIP_LENGTH ->
                "Quan hệ không được vượt quá $MAX_RELATIONSHIP_LENGTH ký tự"
            allergies.length > MAX_MEDICAL_TEXT_LENGTH ->
                "Tiền sử dị ứng không được vượt quá $MAX_MEDICAL_TEXT_LENGTH ký tự"
            chronicDiseases.length > MAX_MEDICAL_TEXT_LENGTH ->
                "Bệnh mãn tính không được vượt quá $MAX_MEDICAL_TEXT_LENGTH ký tự"
            emergencyName.length > MAX_EMERGENCY_NAME_LENGTH ->
                "Tên người liên hệ khẩn cấp không được vượt quá $MAX_EMERGENCY_NAME_LENGTH ký tự"
            emergencyPhone.isNotEmpty() && !EMERGENCY_PHONE_PATTERN.matches(emergencyPhone) ->
                "Số điện thoại liên hệ khẩn cấp không đúng định dạng"
            heightText.isNotEmpty() && heightValue == null ->
                "Chiều cao không hợp lệ"
            heightValue != null && heightValue.scale() > MAX_HEIGHT_FRACTION_DIGITS ->
                "Chiều cao chỉ được tối đa $MAX_HEIGHT_FRACTION_DIGITS chữ số thập phân"
            heightValue != null && (heightValue < MIN_HEIGHT_CM || heightValue > MAX_HEIGHT_CM) ->
                "Chiều cao phải trong khoảng 30 - 250 cm"
            weightText.isNotEmpty() && weightValue == null ->
                "Cân nặng không hợp lệ"
            weightValue != null && weightValue.scale() > MAX_WEIGHT_FRACTION_DIGITS ->
                "Cân nặng chỉ được tối đa $MAX_WEIGHT_FRACTION_DIGITS chữ số thập phân"
            weightValue != null && (weightValue < MIN_WEIGHT_KG || weightValue > MAX_WEIGHT_KG) ->
                "Cân nặng phải trong khoảng 1 - 150 kg"
            parsedBirthday == null ->
                "Ngày sinh không hợp lệ"
            parsedBirthday.isAfter(LocalDate.now(BUSINESS_ZONE)) ->
                "Ngày sinh không được nằm trong tương lai"
            else -> null
        }

        if (validationError != null) {
            _uiState.update {
                it.copy(error = validationError)
            }
            isSavingMedical.set(false)
            return
        }

        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isSaving = true, error = null, successMessage = null) }
                val result = repository.updateProfile(
                    profileId = profileId,
                    fullName = fullName,
                    birthday = birthday,
                    gender = gender,
                    relationship = relationship,
                    height = heightD,
                    weight = weightD,
                    bloodType = state.bloodType,
                    allergy = allergies.ifBlank { null },
                    medicalHistory = chronicDiseases.ifBlank { null },
                    emergencyContactName = emergencyName.ifBlank { null },
                    emergencyContactPhone = emergencyPhone.ifBlank { null }
                )

                result.onSuccess {
                    if (!isCurrentProfileRequest(requestToken, profileId)) return@onSuccess
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = "Cập nhật hồ sơ sức khỏe thành công."
                        )
                    }
                    loadProfile(profileId, clearSuccessMessage = false, isRefresh = true)
                }.onFailure { e ->
                    if (!isCurrentProfileRequest(requestToken, profileId)) return@onFailure
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = e.userMessage("Cap nhat that bai")
                        )
                    }
                }
            } finally {
                isSavingMedical.set(false)
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, successMessage = null) }
    }
}

private fun parseDecimal(value: String): BigDecimal? =
    if (value.isBlank()) null else runCatching { BigDecimal(value) }.getOrNull()

class UserMedicalViewModelFactory(
    private val repository: MedicalProfileDataSource,
    private val growthApi: GrowthApi
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(UserMedicalViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return UserMedicalViewModel(repository, growthApi) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

private fun String.filterNumericInput(): String {
    var hasDot = false
    return filter { char ->
        when {
            char.isDigit() -> true
            char == '.' && !hasDot -> {
                hasDot = true
                true
            }
            else -> false
        }
    }
}
