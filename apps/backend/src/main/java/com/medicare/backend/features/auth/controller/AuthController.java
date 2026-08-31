package com.medicare.backend.features.auth.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.dto.request.LoginRequest;
import com.medicare.backend.features.auth.dto.request.RegisterRequest;
import com.medicare.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.medicare.backend.features.auth.dto.request.GoogleLoginRequest;
import com.medicare.backend.features.auth.dto.request.ResetPasswordRequest;
import com.medicare.backend.features.auth.dto.request.RefreshTokenRequest;
import com.medicare.backend.features.auth.dto.response.AuthResponse;
import com.medicare.backend.features.auth.dto.response.UserInfoResponse;
import com.medicare.backend.features.auth.service.AuthService;
import com.medicare.backend.features.auth.service.AuthRateLimitService;
import com.medicare.backend.features.auth.service.AuthRateLimitService.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimitService rateLimitService;

    public AuthController(AuthService authService, AuthRateLimitService rateLimitService) {
        this.authService = authService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @RequestBody @Valid RegisterRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.REGISTER, httpRequest.getRemoteAddr(), request.getEmail());
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đăng ký tài khoản thành công", response));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @RequestBody @Valid LoginRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.LOGIN, httpRequest.getRemoteAddr(), request.getEmail());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> loginWithGoogle(
            @RequestBody @Valid GoogleLoginRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.GOOGLE_LOGIN, httpRequest.getRemoteAddr(), null);
        AuthResponse response = authService.loginWithGoogle(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập bằng Google thành công", response));
    }

    @GetMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<UserInfoResponse>> getCurrentUser() {
        UserInfoResponse response = authService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteCurrentUser(
            @RequestBody @Valid DeleteAccountRequest request) {
        authService.deleteCurrentUser(request);
        return ResponseEntity.ok(ApiResponse.success("Account deletion completed"));
    }

    @PutMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<ApiResponse<UserInfoResponse>> updateCurrentUser(
            @RequestBody @Valid com.medicare.backend.features.auth.dto.request.UpdateUserRequest request) {
        UserInfoResponse response = authService.updateCurrentUser(request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật thông tin tài khoản thành công", response));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @RequestBody @Valid com.medicare.backend.features.auth.dto.request.RefreshTokenRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.REFRESH, httpRequest.getRemoteAddr(), request.getRefreshToken());
        AuthResponse response = authService.refreshToken(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Làm mới phiên đăng nhập thành công", response));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody @Valid RefreshTokenRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Dang xuat thanh cong"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @RequestBody @Valid ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.FORGOT_PASSWORD, httpRequest.getRemoteAddr(), request.getEmail());
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(
                "Nếu email tồn tại, mã OTP sẽ được gửi đến địa chỉ đó."
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @RequestBody @Valid ResetPasswordRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.enforce(Operation.RESET_PASSWORD, httpRequest.getRemoteAddr(), request.getEmail());
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công."));
    }
}
