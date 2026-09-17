package com.example.medicare.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.requireSuccess
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.auth.domain.model.AppRole
import com.example.medicare.feature.auth.data.remote.AuthApi
import com.example.medicare.feature.auth.domain.model.hasUsableTokens
import com.example.medicare.feature.auth.domain.model.ForgotPasswordRequest
import com.example.medicare.feature.auth.domain.model.LoginRequest
import com.example.medicare.feature.auth.domain.model.RegisterRequest
import com.example.medicare.feature.auth.domain.model.ResetPasswordRequest
import com.example.medicare.feature.auth.domain.model.RefreshTokenRequest
import com.example.medicare.feature.auth.domain.model.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

sealed class AuthState {
    data object Idle : AuthState()
    data object Loading : AuthState()
    data class Success(val message: String? = null) : AuthState()
    data class Error(val error: String) : AuthState()
}

sealed class ForgotPasswordState {
    data object Idle : ForgotPasswordState()
    data object Loading : ForgotPasswordState()
    data class OtpSent(val error: String? = null, val isLoading: Boolean = false) : ForgotPasswordState()
    data object ResetSuccess : ForgotPasswordState()
    data class EmailError(val error: String) : ForgotPasswordState()
}


internal class AuthRequestGate {
    private val inFlight = AtomicBoolean(false)

    fun tryAcquire(): Boolean = inFlight.compareAndSet(false, true)

    fun release() {
        inFlight.set(false)
    }
}

class AuthViewModel(
    private val authApi: AuthApi,
    private val secureSessionManager: SecureSessionManager
) : ViewModel() {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _forgotPasswordState = MutableStateFlow<ForgotPasswordState>(ForgotPasswordState.Idle)
    val forgotPasswordState: StateFlow<ForgotPasswordState> = _forgotPasswordState.asStateFlow()

    private val _currentUser = MutableStateFlow<UserInfo?>(null)
    val currentUser: StateFlow<UserInfo?> = _currentUser.asStateFlow()

    private val _currentUserRole = MutableStateFlow(secureSessionManager.getUserRole().toAppRole())
    private val authRequestGate = AuthRequestGate()
    private val forgotPasswordGate = AuthRequestGate()
    val currentUserRole: StateFlow<AppRole?> = _currentUserRole.asStateFlow()

    init {
        viewModelScope.launch {
            secureSessionManager.userRoleFlow.collect { role ->
                _currentUserRole.value = role.toAppRole()
            }
        }
    }

    fun login(email: String, password: String) {
        if (!authRequestGate.tryAcquire()) return
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val response = withContext(Dispatchers.IO) {
                    authApi.login(LoginRequest(email, password))
                }
                if (response.isSuccessful) {
                    val envelope = response.body()
                    runCatching {
                        val auth = envelope.requireData(
                            fallback = "Đăng nhập thất bại",
                            missingDataMessage = "Không nhận được dữ liệu đăng nhập"
                        )
                        check(auth.hasUsableTokens()) { "Không nhận được token đăng nhập hợp lệ" }
                        withContext(Dispatchers.IO) {
                            secureSessionManager.clearAll()
                            secureSessionManager.saveSession(auth.accessToken, auth.refreshToken)
                            auth.profileId?.let { secureSessionManager.saveProfileIdSync(it) }
                            auth.isProfileComplete?.let { secureSessionManager.saveIsProfileCompleteSync(it) }
                            auth.user?.let(::persistAuthenticatedUser)
                                ?: pullCurrentUser()?.let(::persistAuthenticatedUser)
                        }
                        _authState.value = AuthState.Success(envelope?.message ?: "Đăng nhập thành công")
                    }.onFailure { error ->
                        _authState.value = AuthState.Error(error.userMessage("Đăng nhập thất bại"))
                    }
                } else {
                    _authState.value = AuthState.Error(response.errorMessage("Đăng nhập thất bại"))
                }
            } catch (e: Exception) {
                _authState.value = AuthState.Error(e.userMessage("Lỗi kết nối"))
            }
        }.invokeOnCompletion { authRequestGate.release() }
    }

    fun loginWithGoogle(idToken: String) {
        if (!authRequestGate.tryAcquire()) return
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val response = withContext(Dispatchers.IO) {
                    authApi.loginWithGoogle(com.example.medicare.feature.auth.domain.model.GoogleLoginRequest(idToken))
                }
                if (response.isSuccessful) {
                    val envelope = response.body()
                    runCatching {
                        val auth = envelope.requireData(
                            fallback = "Đăng nhập bằng Google thất bại",
                            missingDataMessage = "Không nhận được dữ liệu đăng nhập"
                        )
                        check(auth.hasUsableTokens()) { "Không nhận được token đăng nhập hợp lệ" }
                        withContext(Dispatchers.IO) {
                            secureSessionManager.clearAll()
                            secureSessionManager.saveSession(auth.accessToken, auth.refreshToken)
                            auth.profileId?.let { secureSessionManager.saveProfileIdSync(it) }
                            auth.isProfileComplete?.let { secureSessionManager.saveIsProfileCompleteSync(it) }
                            auth.user?.let(::persistAuthenticatedUser)
                                ?: pullCurrentUser()?.let(::persistAuthenticatedUser)
                        }
                        _authState.value = AuthState.Success(envelope?.message ?: "Đăng nhập thành công")
                    }.onFailure { error ->
                        _authState.value = AuthState.Error(error.userMessage("Đăng nhập bằng Google thất bại"))
                    }
                } else {
                    _authState.value = AuthState.Error(response.errorMessage("Đăng nhập bằng Google thất bại"))
                }
            } catch (e: Exception) {
                _authState.value = AuthState.Error(e.userMessage("Lỗi kết nối"))
            }
        }.invokeOnCompletion { authRequestGate.release() }
    }

    fun register(email: String, password: String, fullName: String, phoneNumber: String) {
        if (!authRequestGate.tryAcquire()) return
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val response = withContext(Dispatchers.IO) {
                    authApi.register(RegisterRequest(email, password, fullName, phoneNumber))
                }
                val envelope = response.body()
                val auth = envelope?.data
                if (response.isSuccessful) {
                    runCatching { envelope.requireSuccess("Đăng ký thất bại") }
                        .onFailure { error ->
                            _authState.value = AuthState.Error(error.userMessage("Đăng ký thất bại"))
                            return@launch
                        }
                    if (auth != null) {
                        check(auth.hasUsableTokens()) { "Không nhận được token đăng nhập hợp lệ" }
                        withContext(Dispatchers.IO) {
                            secureSessionManager.clearAll()
                            secureSessionManager.saveSession(auth.accessToken, auth.refreshToken)
                            auth.profileId?.let { secureSessionManager.saveProfileIdSync(it) }
                            auth.isProfileComplete?.let { secureSessionManager.saveIsProfileCompleteSync(it) }
                            auth.user?.let(::persistAuthenticatedUser)
                                ?: pullCurrentUser()?.let(::persistAuthenticatedUser)
                        }
                    }
                    _authState.value = AuthState.Success(envelope?.message ?: "Đăng ký thành công")
                } else {
                    _authState.value = AuthState.Error(response.errorMessage("Đăng ký thất bại"))
                }
            } catch (e: Exception) {
                _authState.value = AuthState.Error(e.userMessage("Lỗi kết nối"))
            }
        }.invokeOnCompletion { authRequestGate.release() }
    }

    fun forgotPassword(email: String) {
        if (!forgotPasswordGate.tryAcquire()) return
        val otpFlowActive = _forgotPasswordState.value is ForgotPasswordState.OtpSent
        viewModelScope.launch {
            _forgotPasswordState.value = if (otpFlowActive) {
                ForgotPasswordState.OtpSent(isLoading = true)
            } else {
                ForgotPasswordState.Loading
            }
            try {
                val response = withContext(Dispatchers.IO) {
                    authApi.forgotPassword(ForgotPasswordRequest(email))
                }
                if (response.isSuccessful) {
                    response.requireSuccess("Gửi mã thất bại")
                    _forgotPasswordState.value = ForgotPasswordState.OtpSent()
                } else {
                    val error = response.errorMessage("Gửi mã thất bại")
                    _forgotPasswordState.value = if (otpFlowActive) {
                        ForgotPasswordState.OtpSent(error = error)
                    } else {
                        ForgotPasswordState.EmailError(error)
                    }
                }
            } catch (e: Exception) {
                val error = e.userMessage("Lỗi kết nối")
                _forgotPasswordState.value = if (otpFlowActive) {
                    ForgotPasswordState.OtpSent(error = error)
                } else {
                    ForgotPasswordState.EmailError(error)
                }
            } finally {
                forgotPasswordGate.release()
            }
        }
    }

    fun resetPassword(email: String, otp: String, newPassword: String, confirmPassword: String) {
        viewModelScope.launch {
            _forgotPasswordState.value = ForgotPasswordState.OtpSent(isLoading = true)
            try {
                val response = withContext(Dispatchers.IO) {
                    authApi.resetPassword(ResetPasswordRequest(email, otp, newPassword, confirmPassword))
                }
                if (response.isSuccessful) {
                    response.requireSuccess("Đặt lại mật khẩu thất bại")
                    _forgotPasswordState.value = ForgotPasswordState.ResetSuccess
                } else {
                    _forgotPasswordState.value = ForgotPasswordState.OtpSent(
                        error = response.errorMessage("Đặt lại mật khẩu thất bại")
                    )
                }
            } catch (e: Exception) {
                _forgotPasswordState.value = ForgotPasswordState.OtpSent(error = e.userMessage("Lỗi kết nối"))
            }
        }
    }

    fun refreshCurrentUser() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { pullCurrentUser() }
            }.getOrNull()?.let { user ->
                _currentUser.value = user
            }
        }
    }

    suspend fun logoutFromServer() {
        val refreshToken = secureSessionManager.getRefreshToken() ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                authApi.logout(RefreshTokenRequest(refreshToken))
            }
        }
    }

    suspend fun logout() {
        val refreshToken = secureSessionManager.getRefreshToken()
        try {
            if (!refreshToken.isNullOrBlank()) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        authApi.logout(RefreshTokenRequest(refreshToken))
                    }
                }
            }
        } finally {
            secureSessionManager.clearAll()
            _currentUser.value = null
        }
    }

    fun resetForgotPasswordState() {
        _forgotPasswordState.value = ForgotPasswordState.Idle
    }

    fun resetState() {
        _authState.value = AuthState.Idle
    }

    private suspend fun pullCurrentUser(): UserInfo? {
        val response = authApi.getMe()
        if (!response.isSuccessful) return null
        return runCatching {
            response.requireData("Không thể tải thông tin tài khoản").also(::persistAuthenticatedUser)
        }.getOrNull()
    }

    private fun persistAuthenticatedUser(user: UserInfo) {
        secureSessionManager.saveUserIdSync(user.id)
        secureSessionManager.saveUserRoleSync(user.role)
        secureSessionManager.saveUserEmailSync(user.email)
        secureSessionManager.saveUserNameSync(user.fullName)
        secureSessionManager.saveUserAvatarSync(user.avatarUrl)
        _currentUser.value = user
    }

    private fun String?.toAppRole(): AppRole? {
        val normalized = this?.trim()?.removePrefix("ROLE_")?.uppercase() ?: return null
        return AppRole.entries.firstOrNull { it.name == normalized }
    }
}

class AuthViewModelFactory(
    private val authApi: AuthApi,
    private val secureSessionManager: SecureSessionManager
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AuthViewModel(authApi, secureSessionManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
