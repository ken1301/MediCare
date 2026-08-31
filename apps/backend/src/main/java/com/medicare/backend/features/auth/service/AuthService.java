package com.medicare.backend.features.auth.service;

import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.dto.request.LoginRequest;
import com.medicare.backend.features.auth.dto.request.RegisterRequest;
import com.medicare.backend.features.auth.dto.response.AuthResponse;
import com.medicare.backend.features.auth.dto.response.UserInfoResponse;

import com.medicare.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.medicare.backend.features.auth.dto.request.ResetPasswordRequest;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    UserInfoResponse getCurrentUser();
    void deleteCurrentUser(DeleteAccountRequest request);
    UserInfoResponse updateCurrentUser(com.medicare.backend.features.auth.dto.request.UpdateUserRequest request);
    AuthResponse refreshToken(String refreshToken);
    void logout(String refreshToken);
    void forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);
    AuthResponse loginWithGoogle(com.medicare.backend.features.auth.dto.request.GoogleLoginRequest request);
}
