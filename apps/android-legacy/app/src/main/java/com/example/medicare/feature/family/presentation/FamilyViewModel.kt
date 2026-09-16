package com.example.medicare.feature.family.presentation

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.feature.family.domain.port.FamilyDataSource
import com.example.medicare.feature.family.domain.model.FamilyDetailResponse
import com.example.medicare.feature.family.domain.model.FamilyInvitationItem
import com.example.medicare.feature.family.domain.model.FamilyJoinCodeResponse
import com.example.medicare.feature.family.domain.model.FamilySummary
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import retrofit2.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FAMILY_BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

internal const val MAX_DEPENDENT_NAME_LENGTH = 100
internal const val INVALID_FAMILY_ID_MESSAGE = "Gia đình không hợp lệ"
internal const val INVALID_INVITATION_ID_MESSAGE = "Lời mời không hợp lệ"
private const val MAX_DEPENDENT_RELATIONSHIP_LENGTH = 50
private val DEPENDENT_GENDER_OPTIONS = setOf("Nam", "Nữ", "Khác")

data class FamilyUiState(
    val isLoading: Boolean = false,
    val isInvitationsLoading: Boolean = false,
    val isBusy: Boolean = false,
    val myFamilies: List<FamilySummary> = emptyList(),
    val activeFamilyId: Long? = null,
    val activeFamily: FamilyDetailResponse? = null,
    val receivedInvitations: List<FamilyInvitationItem> = emptyList(),
    val sentInvitations: List<FamilyInvitationItem> = emptyList(),
    val invitationError: String? = null,
    val joinCodeInfo: FamilyJoinCodeResponse? = null,
    val error: String? = null,
    val message: String? = null,
    val inFlightInvitationIds: Set<Long> = emptySet()
)

class FamilyViewModel(
    private val repository: FamilyDataSource,
    val currentUserId: Long? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(FamilyUiState())
    val uiState: StateFlow<FamilyUiState> = _uiState.asStateFlow()

    private val detailRequestToken = java.util.concurrent.atomic.AtomicLong(0L)
    private val familiesRequestToken = java.util.concurrent.atomic.AtomicLong(0L)
    private val invitationsRequestToken = java.util.concurrent.atomic.AtomicLong(0L)
    private val joinCodeRequestToken = java.util.concurrent.atomic.AtomicLong(0L)
    private fun tryAcquireBusy(): Boolean {
        var acquired = false
        _uiState.update { current ->
            if (current.isBusy) {
                current
            } else {
                acquired = true
                current.copy(isBusy = true, error = null)
            }
        }
        return acquired
    }


    init {
        viewModelScope.launch {
            val activeIdStr = repository.getActiveFamilyId()
            val id = activeIdStr?.toLongOrNull()?.takeIf { it > 0L }
            var shouldLoad = false
            _uiState.update { current ->
                if (current.activeFamilyId != null) {
                    current
                } else {
                    shouldLoad = id != null
                    current.copy(activeFamilyId = id)
                }
            }
            if (shouldLoad && id != null) loadActiveFamilyDetail(id)
        }
        loadFamilies()
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun loadFamilies() {
        val requestToken = familiesRequestToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = repository.getMyFamilyList()
            if (requestToken != familiesRequestToken.get()) return@launch
            result.onSuccess { families ->
                var staleActiveFamily = false
                _uiState.update { current ->
                    if (requestToken == familiesRequestToken.get()) {
                        staleActiveFamily = current.activeFamilyId != null
                            && families.none { it.id == current.activeFamilyId }
                        if (staleActiveFamily) {
                            current.copy(
                                isLoading = false,
                                isBusy = false,
                                myFamilies = families,
                                activeFamilyId = null,
                                activeFamily = null,
                                isInvitationsLoading = false,
                                sentInvitations = emptyList(),
                                joinCodeInfo = null,
                            )
                        } else {
                            current.copy(isLoading = false, myFamilies = families)
                        }
                    } else {
                        current
                    }
                }
                if (staleActiveFamily) {
                    detailRequestToken.incrementAndGet()
                    invitationsRequestToken.incrementAndGet()
                    joinCodeRequestToken.incrementAndGet()
                    repository.saveActiveFamilyId("")
                }
            }.onFailure { e ->
                _uiState.update { current ->
                    if (requestToken == familiesRequestToken.get()) {
                        current.copy(isLoading = false, error = e.toSafeUserMessage("Không thể tải danh sách gia đình"))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun selectFamily(familyId: Long) {
        if (familyId <= 0L) {
            _uiState.update { it.copy(error = INVALID_FAMILY_ID_MESSAGE) }
            return
        }
        val token = detailRequestToken.incrementAndGet()
        invitationsRequestToken.incrementAndGet()
        joinCodeRequestToken.incrementAndGet()
        _uiState.update { it.copy(joinCodeInfo = null, isBusy = false) }

        _uiState.update {
            it.copy(
                activeFamilyId = familyId,
                activeFamily = null,
                isInvitationsLoading = false,
                sentInvitations = emptyList(),
                error = null,
                joinCodeInfo = null
            )
        }
        viewModelScope.launch {
            repository.saveActiveFamilyId(familyId.toString())
            loadActiveFamilyDetailInternal(familyId, token)
        }
    }

    private fun loadActiveFamilyDetail(familyId: Long) {
        if (familyId <= 0L) {
            _uiState.update { it.copy(error = INVALID_FAMILY_ID_MESSAGE) }
            return
        }
        val token = detailRequestToken.incrementAndGet()
        loadActiveFamilyDetailInternal(familyId, token)
    }

    private fun loadActiveFamilyDetailInternal(familyId: Long, requestToken: Long) {
        viewModelScope.launch {
            if (requestToken != detailRequestToken.get()) return@launch
            if (familyId <= 0L) {
                _uiState.update { it.copy(isLoading = false, error = INVALID_FAMILY_ID_MESSAGE) }
                return@launch
            }
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = repository.getFamilyById(familyId)
            if (requestToken != detailRequestToken.get()) return@launch
            result.onSuccess { detail ->
                _uiState.update { it.copy(isLoading = false, activeFamily = detail) }
            }.onFailure { e ->
                _uiState.update { it.copy(isLoading = false, error = e.toSafeUserMessage("Không thể tải thông tin gia đình")) }
            }
        }
    }

    fun createFamily(name: String) {
        val trimmedName = name.trim()
        if (trimmedName.length < 2) {
            _uiState.update { it.copy(error = "Vui lòng nhập tên gia đình tối thiểu 2 ký tự") }
            return
        }

        if (!tryAcquireBusy()) return
        viewModelScope.launch {
            val result = repository.createFamily(trimmedName)
            result.onSuccess { family ->
                repository.saveActiveFamilyId(family.id.toString())
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeFamilyId = family.id,
                        sentInvitations = emptyList(),
                        message = "Tạo gia đình thành công"
                    )
                }
                loadFamilies()
                loadActiveFamilyDetail(family.id)
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tạo gia đình")) }
            }
        }
    }

    fun loadInvitations() {
        val requestedFamilyId = _uiState.value.activeFamilyId
        val requestToken = invitationsRequestToken.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isInvitationsLoading = true, invitationError = null) }
            val receivedRes = repository.getReceivedInvitations()
            val sentRes = repository.getSentInvitations()

            if (requestToken != invitationsRequestToken.get()) return@launch

            val received = receivedRes.getOrNull()?.filter { it.status == "PENDING" }
            val sent = sentRes.getOrNull()
            val filteredSent = if (requestedFamilyId != null) {
                sent?.filter { it.familyId == requestedFamilyId }
            } else {
                emptyList()
            }

            val errors = listOfNotNull(
                receivedRes.exceptionOrNull()?.toSafeUserMessage("Không thể tải lời mời gia đình"),
                sentRes.exceptionOrNull()?.toSafeUserMessage("Không thể tải lời mời gia đình"),
            )
            _uiState.update { current ->
                if (current.activeFamilyId != requestedFamilyId || requestToken != invitationsRequestToken.get()) {
                    return@update current
                }

                val newSentInvitations = if (requestedFamilyId == null) {
                    emptyList()
                } else {
                    filteredSent ?: current.sentInvitations
                }

                current.copy(
                    isInvitationsLoading = false,
                    receivedInvitations = received ?: current.receivedInvitations,
                    sentInvitations = newSentInvitations,
                    invitationError = errors.firstOrNull(),
                )
            }
        }
    }

    fun inviteMember(email: String, role: String) {
        val activeFamilyId = _uiState.value.activeFamilyId?.takeIf { it > 0L }
        if (activeFamilyId == null) {
            _uiState.update { it.copy(error = "Vui lòng chọn gia đình trước khi gửi lời mời") }
            return
        }

        val trimmedEmail = email.trim()
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            _uiState.update { it.copy(error = "Email không đúng định dạng") }
            return
        }

        var acquired = false
        _uiState.update { current ->
            if (current.isBusy) {
                current
            } else {
                acquired = true
                current.copy(isBusy = true, error = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            val result = repository.inviteMember(activeFamilyId, trimmedEmail, role)
            result.onSuccess {
                _uiState.update { it.copy(isBusy = false, message = "Đã gửi lời mời") }
                repository.getSentInvitations().onSuccess { list ->
                    val filteredSent = list.filter { it.familyId == activeFamilyId }
                    _uiState.update { current ->
                        if (current.activeFamilyId == activeFamilyId) {
                            current.copy(sentInvitations = filteredSent)
                        } else {
                            current
                        }
                    }
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể gửi lời mời gia đình")) }
            }
        }
    }

    fun handleInvitation(inviteId: Long, accept: Boolean) {
        if (inviteId <= 0L) {
            _uiState.update { it.copy(error = INVALID_INVITATION_ID_MESSAGE) }
            return
        }
        if (_uiState.value.inFlightInvitationIds.contains(inviteId)) {
            return
        }
        _uiState.update { it.copy(inFlightInvitationIds = it.inFlightInvitationIds + inviteId) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isBusy = true, error = null) }
                val result = if (accept) {
                    repository.acceptInvitation(inviteId)
                } else {
                    repository.rejectInvitation(inviteId)
                }

                result.onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            message = if (accept) "Đã chấp nhận lời mời" else "Đã từ chối lời mời"
                        )
                    }
                    loadInvitations()
                    if (accept) {
                        loadFamilies()
                    }
                }.onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể xử lý lời mời gia đình")) }
                }
            } finally {
                _uiState.update { it.copy(inFlightInvitationIds = it.inFlightInvitationIds - inviteId) }
            }
        }
    }

    fun joinFamilyByCode(code: String, role: String) {
        val normalizedCode = code.trim().uppercase()
        if (normalizedCode.isBlank()) {
            _uiState.update { it.copy(error = "Vui lòng nhập mã gia đình") }
            return
        }

        if (!tryAcquireBusy()) return
        viewModelScope.launch {
            val result = repository.joinFamilyByCode(normalizedCode, role)
            result.onSuccess { family ->
                repository.saveActiveFamilyId(family.id.toString())
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeFamilyId = family.id,
                        activeFamily = family,
                        sentInvitations = emptyList(),
                        message = "Tham gia thành công"
                    )
                }
                loadFamilies()
                loadJoinCode()
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tham gia gia đình bằng mã")) }
            }
        }
    }

    fun joinFamilyByQr(file: File, role: String) {
        if (!tryAcquireBusy()) return
        viewModelScope.launch {
            val result = repository.joinFamilyByQr(file, role)
            result.onSuccess { family ->
                repository.saveActiveFamilyId(family.id.toString())
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeFamilyId = family.id,
                        activeFamily = family,
                        sentInvitations = emptyList(),
                        message = "Tham gia bằng QR thành công"
                    )
                }
                loadFamilies()
                loadJoinCode()
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tham gia gia đình bằng QR")) }
            }
        }
    }

    fun joinFamilyByQr(context: Context, uri: Uri, role: String) {
        if (!tryAcquireBusy()) return
        viewModelScope.launch {
            var tempFile: File? = null
            try {
                tempFile = withContext(Dispatchers.IO) {
                    copyQrImageToCache(context.applicationContext, uri)
                }
                val result = repository.joinFamilyByQr(tempFile, role)
                result.onSuccess { family ->
                    repository.saveActiveFamilyId(family.id.toString())
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeFamilyId = family.id,
                            activeFamily = family,
                            sentInvitations = emptyList(),
                            message = "Tham gia bằng QR thành công"
                        )
                    }
                    loadFamilies()
                    loadJoinCode()
                }.onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tham gia gia đình bằng QR")) }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = e.toSafeUserMessage("Không thể đọc ảnh QR")
                    )
                }
            } finally {
                withContext(Dispatchers.IO) {
                    tempFile?.delete()
                }
            }
        }
    }

    fun loadJoinCode() {
        val requestedFamilyId = _uiState.value.activeFamilyId
        if (requestedFamilyId == null) {
            _uiState.update { it.copy(joinCodeInfo = null) }
            return
        }

        if (!tryAcquireBusy()) return
        val requestToken = joinCodeRequestToken.incrementAndGet()
        viewModelScope.launch {
            if (_uiState.value.activeFamilyId != requestedFamilyId) return@launch
            val result = repository.getFamilyJoinCode()
            result.onSuccess { codeInfo ->
                _uiState.update { current ->
                    if (current.activeFamilyId != requestedFamilyId || joinCodeRequestToken.get() != requestToken) {
                        current
                    } else {
                        current.copy(isBusy = false, joinCodeInfo = codeInfo)
                    }
                }
            }.onFailure {
                _uiState.update { current ->
                    if (current.activeFamilyId != requestedFamilyId || joinCodeRequestToken.get() != requestToken) {
                        current
                    } else {
                        current.copy(isBusy = false, joinCodeInfo = null)
                    }
                }
            }
        }
    }

    fun rotateJoinCode() {
        val requestedFamilyId = _uiState.value.activeFamilyId ?: return
        if (!tryAcquireBusy()) return
        val requestToken = joinCodeRequestToken.incrementAndGet()
        viewModelScope.launch {
            if (_uiState.value.activeFamilyId != requestedFamilyId) return@launch
            val result = repository.rotateFamilyJoinCode()
            result.onSuccess { codeInfo ->
                _uiState.update { current ->
                    if (current.activeFamilyId != requestedFamilyId || joinCodeRequestToken.get() != requestToken) {
                        current
                    } else {
                        current.copy(
                            isBusy = false,
                            joinCodeInfo = codeInfo,
                            message = "Đã tạo lại mã gia đình"
                        )
                    }
                }
            }.onFailure { e ->
                _uiState.update { current ->
                    if (current.activeFamilyId != requestedFamilyId || joinCodeRequestToken.get() != requestToken) {
                        current
                    } else {
                        current.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tạo lại mã gia đình"))
                    }
                }
            }
        }
    }

    fun onCreateDependentSubmit(name: String, dob: String, gender: String, relation: String) {
        val familyId = _uiState.value.activeFamilyId?.takeIf { it > 0L } ?: run {
            _uiState.update { it.copy(error = "Vui lòng chọn gia đình trước khi tạo hồ sơ người phụ thuộc") }
            return
        }
        val normalizedName = name.trim()
        val normalizedRelation = relation.trim()

        val textValidationError = when {
            normalizedName.isEmpty() -> "Họ và tên không được để trống"
            normalizedName.length > MAX_DEPENDENT_NAME_LENGTH ->
                "Họ và tên không được vượt quá $MAX_DEPENDENT_NAME_LENGTH ký tự"
            normalizedRelation.isEmpty() -> "Mối quan hệ không được để trống"
            normalizedRelation.length > MAX_DEPENDENT_RELATIONSHIP_LENGTH ->
                "Mối quan hệ không được vượt quá $MAX_DEPENDENT_RELATIONSHIP_LENGTH ký tự"
            gender !in DEPENDENT_GENDER_OPTIONS -> "Vui lòng chọn giới tính"
            else -> null
        }
        if (textValidationError != null) {
            _uiState.update { it.copy(error = textValidationError) }
            return
        }
        
        val parsedDob = runCatching {
            LocalDate.parse(
                dob.trim(),
                DateTimeFormatter.ofPattern("d/M/uuuu")
                    .withResolverStyle(ResolverStyle.STRICT)
            )
        }.getOrNull()
        if (parsedDob == null) {
            _uiState.update { it.copy(error = "Ngày sinh không hợp lệ") }
            return
        }
        if (parsedDob.isAfter(LocalDate.now(FAMILY_BUSINESS_ZONE))) {
            _uiState.update { it.copy(error = "Ngày sinh không được ở tương lai") }
            return
        }
        val formattedDob = parsedDob.toString()
        
        val genderEnum = when (gender) {
            "Nam" -> "MALE"
            "Nữ" -> "FEMALE"
            "Khác" -> "OTHER"
            else -> error("validated gender is not supported")
        }

        if (!tryAcquireBusy()) return
        viewModelScope.launch {
            _uiState.update { it.copy(message = null) }
            val request = com.example.medicare.feature.family.domain.model.CreateDependentRequest(
                familyId = familyId,
                fullName = normalizedName,
                dateOfBirth = formattedDob,
                gender = genderEnum,
                relationship = normalizedRelation
            )
            
            val result = repository.createDependentProfile(request)
            result.onSuccess {
                _uiState.update { state ->
                    if (state.activeFamilyId == familyId) state.copy(isBusy = false, message = "Đã tạo hồ sơ người phụ thuộc") else state
                }
                if (_uiState.value.activeFamilyId == familyId) {
                    loadActiveFamilyDetail(familyId)
                }
            }.onFailure { e ->
                _uiState.update { state ->
                    if (state.activeFamilyId == familyId) state.copy(isBusy = false, error = e.toSafeUserMessage("Không thể tạo hồ sơ người phụ thuộc")) else state
                }
            }
        }
    }
}

internal fun Throwable?.toSafeUserMessage(fallback: String): String {
    if (this == null) return fallback
    if (this is IOException || this is HttpException) return fallback
    val msg = message?.trim()
    if (msg.isNullOrBlank()) return fallback
    if (msg.contains("://") || msg.contains("SQL", ignoreCase = true) || msg.contains("Exception", ignoreCase = true)) {
        return fallback
    }
    return msg
}

private fun copyQrImageToCache(context: Context, uri: Uri): File {
    val tempFile = File.createTempFile("family-join-qr-", ".img", context.cacheDir)
    context.contentResolver.openInputStream(uri)?.use { input ->
        tempFile.outputStream().use { output ->
            input.copyTo(output)
        }
    } ?: throw IllegalStateException("Không thể đọc ảnh QR")
    return tempFile
}

class FamilyViewModelFactory(
    private val repository: FamilyDataSource,
    private val currentUserId: Long? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(FamilyViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FamilyViewModel(repository, currentUserId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
