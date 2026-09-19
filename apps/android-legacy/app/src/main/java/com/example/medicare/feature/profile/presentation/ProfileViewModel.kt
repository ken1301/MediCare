package com.example.medicare.feature.profile.presentation

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.auth.data.remote.AuthApi
import com.example.medicare.feature.auth.domain.model.UpdateCurrentUserRequest
import com.example.medicare.feature.auth.domain.model.UserInfo
import com.example.medicare.feature.family.data.repository.FamilyRepository
import com.example.medicare.model.HealthProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
private val DISPLAY_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
internal const val MAX_PROFILE_NAME_LENGTH = 100
private const val MAX_PROFILE_PHONE_LENGTH = 20
private val PROFILE_PHONE_REGEX = Regex("^$|^(?=.*[0-9])\\+?[0-9\\s\\-\\(\\)]{7,20}$")

data class ProfileState(
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val birthday: String = "",
    val age: String = "",
    val gender: String = "OTHER",
    val bloodType: String = "UNKNOWN",
    val avatarUri: Uri? = null,
    val medReminder: Boolean = true,
    val apptReminder: Boolean = true,
    val role: String = "USER",
    val memberRole: String = "Thành viên MediCare",
    val error: String? = null,
    val successMessage: String? = null
)

internal fun validateProfileUpdateInput(
    fullName: String,
    phone: String,
    birthday: String,
    today: LocalDate = LocalDate.now(BUSINESS_ZONE),
): String? {
    val normalizedName = fullName.trim()
    when {
        normalizedName.isEmpty() -> return "Họ và tên không được để trống"
        normalizedName.length > MAX_PROFILE_NAME_LENGTH ->
            return "Họ và tên không được vượt quá $MAX_PROFILE_NAME_LENGTH ký tự"
    }

    val normalizedPhone = phone.trim()
    if (normalizedPhone.length > MAX_PROFILE_PHONE_LENGTH || !PROFILE_PHONE_REGEX.matches(normalizedPhone)) {
        return "Số điện thoại không đúng định dạng"
    }

    val normalizedBirthday = birthday.trim()
    if (normalizedBirthday.isNotEmpty()) {
        val parsedBirthday = runCatching { LocalDate.parse(normalizedBirthday, DISPLAY_DATE_FORMAT) }.getOrNull()
            ?: return "Ngày sinh không hợp lệ"
        if (parsedBirthday.isAfter(today)) {
            return "Ngày sinh không được ở tương lai"
        }
    }

    return null
}

class ProfileViewModel(
    private val authApi: AuthApi,
    private val sessionManager: SecureSessionManager,
    private val repository: FamilyRepository
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.userRoleFlow.collect { role ->
                _state.update { current ->
                    current.copy(role = role?.normalizedRole() ?: current.role)
                }
            }
        }
        loadCurrentUser()
    }

    fun onEvent(event: ProfileEvent) {
        when (event) {
            is ProfileEvent.EditClicked -> {
                _state.update { it.copy(isEditing = true) }
            }

            is ProfileEvent.SaveClicked -> {
                viewModelScope.launch {
                    saveCurrentUser()
                }
            }

            is ProfileEvent.FullNameChanged -> _state.update { it.copy(fullName = event.name.take(MAX_PROFILE_NAME_LENGTH)) }
            is ProfileEvent.EmailChanged -> _state.update { it.copy(email = event.email) }
            is ProfileEvent.PhoneChanged -> _state.update { it.copy(phone = event.phone.take(MAX_PROFILE_PHONE_LENGTH)) }
            is ProfileEvent.BirthdayChanged -> {
                val age = event.birthday.completedAgeFromDisplayDate()?.toString().orEmpty()
                _state.update { it.copy(birthday = event.birthday, age = age) }
            }

            is ProfileEvent.GenderChanged -> _state.update { it.copy(gender = event.gender) }
            is ProfileEvent.BloodTypeChanged -> _state.update { it.copy(bloodType = event.bloodType) }
            is ProfileEvent.MedReminderChanged -> _state.update { it.copy(medReminder = event.enabled) }
            is ProfileEvent.ApptReminderChanged -> _state.update { it.copy(apptReminder = event.enabled) }
            is ProfileEvent.AvatarSelected -> {
                _state.update { it.copy(isUploadingAvatar = true, error = null, successMessage = null) }
                viewModelScope.launch {
                    try {
                        val tempFile = withContext(Dispatchers.IO) {
                            val file = java.io.File.createTempFile("avatar-", ".jpg", event.context.cacheDir)
                            event.context.contentResolver.openInputStream(event.uri)?.use { input ->
                                file.outputStream().use { output -> input.copyTo(output) }
                            }
                            file
                        }
                        val result = repository.uploadAvatar(tempFile)
                        result.onSuccess { url ->
                            _state.update {
                                it.copy(
                                    isUploadingAvatar = false,
                                    avatarUri = url.toUri(),
                                    successMessage = "Ảnh đại diện đã tải lên thành công. Bấm Lưu để hoàn tất."
                                )
                            }
                        }.onFailure { e ->
                            _state.update {
                                it.copy(
                                    isUploadingAvatar = false,
                                    error = e.userMessage("Không thể tải ảnh")
                                )
                            }
                        }
                    } catch (e: Exception) {
                        _state.update {
                            it.copy(
                                isUploadingAvatar = false,
                                error = e.userMessage("Lỗi xử lý ảnh")
                            )
                        }
                    }
                }
            }

            is ProfileEvent.ClearMessage -> _state.update { it.copy(error = null, successMessage = null) }
        }
    }

    fun loadCurrentUser() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { authApi.getMe() }
            }.onSuccess { response ->
                if (response.isSuccessful) {
                    runCatching {
                        response.requireData("Không thể tải thông tin tài khoản")
                    }.onSuccess { user ->
                        applyUserInfo(user)
                        mergePersonalHealthProfile()
                    }.onFailure { error ->
                        _state.update {
                            it.copy(error = error.userMessage("Không thể tải thông tin tài khoản"))
                        }
                    }
                } else {
                    _state.update {
                        it.copy(error = response.errorMessage("Không thể tải thông tin tài khoản"))
                    }
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(error = error.userMessage("Không thể tải thông tin tài khoản"))
                }
            }
        }
    }

    private suspend fun saveCurrentUser() {
        val current = _state.value
        val validationError = validateProfileUpdateInput(current.fullName, current.phone, current.birthday)
        if (validationError != null) {
            _state.update { it.copy(isSaving = false, error = validationError, successMessage = null) }
            return
        }
        _state.update { it.copy(isSaving = true, error = null, successMessage = null) }

        runCatching {
            withContext(Dispatchers.IO) {
                authApi.updateCurrentUser(
                    UpdateCurrentUserRequest(
                        fullName = current.fullName.trim(),
                        phone = current.phone.trim().ifBlank { null },
                        dateOfBirth = current.birthday.toApiDateOrNull(),
                        gender = current.gender.takeIf { it.isNotBlank() },
                        avatarUrl = current.avatarUri?.toString()
                    )
                )
            }
        }.onSuccess { response ->
            if (response.isSuccessful) {
                runCatching {
                    response.requireData(
                        fallback = "Không thể cập nhật thông tin tài khoản",
                        missingDataMessage = "Không nhận được thông tin tài khoản đã cập nhật"
                    )
                }.onSuccess { user ->
                    applyUserInfo(user)
                    _state.update {
                        it.copy(
                            isSaving = false,
                            isEditing = false,
                            successMessage = "Thông tin của bạn đã được cập nhật."
                        )
                    }
                }.onFailure { error ->
                    _state.update {
                        it.copy(
                            isSaving = false,
                            error = error.userMessage("Không thể cập nhật thông tin tài khoản")
                        )
                    }
                }
            } else {
                _state.update {
                    it.copy(
                        isSaving = false,
                        error = response.errorMessage("Không thể cập nhật thông tin tài khoản")
                    )
                }
            }
        }.onFailure { error ->
            _state.update {
                it.copy(
                    isSaving = false,
                    error = error.userMessage("Không thể cập nhật thông tin tài khoản")
                )
            }
        }
    }

    private suspend fun mergePersonalHealthProfile() {
        repository.getMyHealthProfile().onSuccess { profile ->
            applyHealthProfileFallback(profile)
        }
    }

    private fun applyHealthProfileFallback(profile: HealthProfile) {
        _state.update { current ->
            val profileBirthday = profile.dateOfBirth.orEmpty()
            val birthday = current.birthday.ifBlank { profileBirthday.toDisplayDateOrBlank() }
            val age = current.age.ifBlank {
                profile.age?.toString() ?: profileBirthday.extractAge()
            }
            current.copy(
                fullName = current.fullName.ifBlank { profile.name },
                birthday = birthday,
                age = age,
                gender = current.gender.takeUnless { it.isBlank() || it == "OTHER" } ?: profile.gender.orDefaultGender(),
                bloodType = current.bloodType.takeUnless { it.isBlank() || it == "UNKNOWN" } ?: profile.bloodType.orDefaultBloodType(),
                avatarUri = current.avatarUri ?: profile.avatarUrl?.let(Uri::parse),
            )
        }
    }

    private fun applyUserInfo(user: UserInfo) {
        sessionManager.saveUserIdSync(user.id)
        sessionManager.saveUserRoleSync(user.role.normalizedRole())
        sessionManager.saveUserAvatarSync(user.avatarUrl)
        _state.update {
            it.copy(
                fullName = user.fullName ?: "",
                email = user.email,
                phone = user.phone ?: "",
                birthday = user.dateOfBirth?.toDisplayDate() ?: "",
                age = user.dateOfBirth?.extractAge().orEmpty(),
                gender = user.gender ?: "OTHER",
                avatarUri = user.avatarUrl?.let(Uri::parse),
                role = user.role.normalizedRole()
            )
        }
    }

    private fun String.toApiDateOrNull(): String? {
        val parsed = runCatching { LocalDate.parse(trim(), DISPLAY_DATE_FORMAT) }.getOrNull()
        return parsed?.toString()
    }

    private fun String.toDisplayDate(): String {
        val parts = split("-")
        return if (parts.size == 3) {
            "${parts[2].padStart(2, '0')}/${parts[1].padStart(2, '0')}/${parts[0]}"
        } else {
            this
        }
    }

    private fun String.toDisplayDateOrBlank(): String =
        if (isBlank()) "" else toDisplayDate()

    private fun String.extractAge(): String {
        val birthDate = runCatching { LocalDate.parse(this) }.getOrNull() ?: return ""
        return Period.between(birthDate, LocalDate.now(BUSINESS_ZONE)).years.coerceAtLeast(0).toString()
    }

    private fun String.completedAgeFromDisplayDate(): Int? {
        val birthDate = runCatching { LocalDate.parse(this, DISPLAY_DATE_FORMAT) }.getOrNull() ?: return null
        return Period.between(birthDate, LocalDate.now(BUSINESS_ZONE)).years.coerceAtLeast(0)
    }
}

private fun String.normalizedRole(): String = removePrefix("ROLE_").uppercase()

private fun String?.orDefaultGender(): String =
    takeUnless { it.isNullOrBlank() } ?: "OTHER"

private fun String?.orDefaultBloodType(): String =
    takeUnless { it.isNullOrBlank() } ?: "UNKNOWN"

sealed interface ProfileEvent {
    data object EditClicked : ProfileEvent
    data object SaveClicked : ProfileEvent
    data class FullNameChanged(val name: String) : ProfileEvent
    data class EmailChanged(val email: String) : ProfileEvent
    data class PhoneChanged(val phone: String) : ProfileEvent
    data class BirthdayChanged(val birthday: String) : ProfileEvent
    data class GenderChanged(val gender: String) : ProfileEvent
    data class BloodTypeChanged(val bloodType: String) : ProfileEvent
    data class MedReminderChanged(val enabled: Boolean) : ProfileEvent
    data class ApptReminderChanged(val enabled: Boolean) : ProfileEvent
    data class AvatarSelected(val context: android.content.Context, val uri: Uri) : ProfileEvent
    data object ClearMessage : ProfileEvent
}

class ProfileViewModelFactory(
    private val authApi: AuthApi,
    private val sessionManager: SecureSessionManager,
    private val repository: FamilyRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ProfileViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ProfileViewModel(authApi, sessionManager, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
