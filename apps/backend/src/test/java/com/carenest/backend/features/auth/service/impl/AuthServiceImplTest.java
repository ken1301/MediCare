package com.carenest.backend.features.auth.service.impl;

import com.carenest.backend.config.security.JwtService;
import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.features.auth.dto.request.GoogleLoginRequest;
import com.carenest.backend.features.auth.dto.request.LoginRequest;
import com.carenest.backend.features.auth.dto.request.UpdateUserRequest;
import com.carenest.backend.features.auth.dto.request.RegisterRequest;
import com.carenest.backend.features.auth.dto.response.UserInfoResponse;
import com.carenest.backend.features.auth.dto.response.AuthResponse;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.AuthProvider;
import com.carenest.backend.features.auth.enums.Gender;
import com.carenest.backend.features.auth.enums.Role;
import com.carenest.backend.features.auth.mapper.UserMapper;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.auth.service.RefreshTokenSessionService;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.SimpleMailMessage;
import com.carenest.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.carenest.backend.features.auth.dto.request.ResetPasswordRequest;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private HealthProfileRepository healthProfileRepository;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserMapper userMapper;
    @Mock
    private JavaMailSender mailSender;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private RefreshTokenSessionService refreshTokenSessionService;
    @Spy
    private SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private AuthServiceImpl authService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateCurrentUser_rejectsInvalidGender() {
        User user = user("patient@example.com");
        UpdateUserRequest request = updateRequest("UNKNOWN");

        authenticateAs(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> authService.updateCurrentUser(request));

        verify(userRepository, never()).save(user);
    }

    @Test
    void register_persistsIncompleteProfileForProfileSetup() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("new@example.com");
        request.setPassword("password123");
        request.setFullName("New User");

        User savedUser = user("new@example.com");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(userMapper.toEntity(request)).thenReturn(savedUser);
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encoded");
        when(userRepository.save(savedUser)).thenReturn(savedUser);
        when(healthProfileRepository.save(any(HealthProfile.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateToken(savedUser)).thenReturn("access-token");
        when(refreshTokenSessionService.issue(savedUser)).thenReturn("refresh-token");

        AuthResponse response = authService.register(request);

        assertEquals("access-token", response.getAccessToken());
        var profileCaptor = org.mockito.ArgumentCaptor.forClass(HealthProfile.class);
        verify(healthProfileRepository).save(profileCaptor.capture());
        assertEquals(null, profileCaptor.getValue().getDateOfBirth());
        assertEquals(null, profileCaptor.getValue().getGender());
    }

    @Test
    void updateCurrentUser_normalizesGenderInput() {
        User user = user("patient@example.com");
        UpdateUserRequest request = updateRequest(" female ");
        UserInfoResponse response = new UserInfoResponse();
        response.setGender("FEMALE");

        authenticateAs(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userMapper.toUserInfoResponse(user)).thenReturn(response);

        UserInfoResponse result = authService.updateCurrentUser(request);

        assertEquals(Gender.FEMALE, user.getGender());
        assertEquals("FEMALE", result.getGender());
        verify(userRepository).save(user);
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, "n/a")
        );
    }

    private User user(String email) {
        return User.builder()
                .email(email)
                .passwordHash("hash")
                .fullName("Patient User")
                .role(Role.USER)
                .isActive(true)
                .isVerified(false)
                .build();
    }

    private UpdateUserRequest updateRequest(String gender) {
        UpdateUserRequest request = new UpdateUserRequest();
        request.setFullName("Patient User");
        request.setGender(gender);
        return request;
    }

    @Test
    void forgotPassword_success() {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("test@example.com");

        when(userRepository.existsByEmail("test@example.com")).thenReturn(true);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        authService.forgotPassword(request);

        verify(valueOperations).set(eq("otp:test@example.com"), any(String.class), any());
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void forgotPassword_userNotFound() {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("notfound@example.com");

        when(userRepository.existsByEmail("notfound@example.com")).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> authService.forgotPassword(request));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void resetPassword_success() {
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("test@example.com");
        request.setOtp("123456");
        request.setNewPassword("newpassword123");
        request.setConfirmPassword("newpassword123");

        User user = user("test@example.com");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("otp:test@example.com")).thenReturn("123456");
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newpassword123")).thenReturn("new_hash");

        authService.resetPassword(request);

        assertEquals("new_hash", user.getPasswordHash());
        verify(userRepository).save(user);
        verify(redisTemplate).delete("otp:test@example.com");
    }

    @Test
    void resetPassword_otpExpired() {
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("test@example.com");
        request.setOtp("123456");
        request.setNewPassword("newpassword123");
        request.setConfirmPassword("newpassword123");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("otp:test@example.com")).thenReturn(null);

        assertThrows(BadRequestException.class, () -> authService.resetPassword(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPassword_otpMismatch() {
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setEmail("test@example.com");
        request.setOtp("123456");
        request.setNewPassword("newpassword123");
        request.setConfirmPassword("newpassword123");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("otp:test@example.com")).thenReturn("654321");

        assertThrows(BadRequestException.class, () -> authService.resetPassword(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    void refreshToken_consumesOldSessionAndReturnsRotatedToken() {
        User user = user("patient@example.com");
        user.setId(42L);
        HealthProfile profile = HealthProfile.builder().user(user).fullName("Patient User").build();
        profile.setId(100L);
        UserInfoResponse userInfo = new UserInfoResponse();

        when(jwtService.extractUsername("old-refresh")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("old-refresh", user)).thenReturn(true);
        when(refreshTokenSessionService.consume(user, "old-refresh")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("new-access");
        when(refreshTokenSessionService.issue(user)).thenReturn("new-refresh");
        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(42L))
                .thenReturn(Optional.of(profile));
        when(userMapper.toUserInfoResponse(user)).thenReturn(userInfo);

        AuthResponse response = authService.refreshToken("old-refresh");

        assertEquals("new-access", response.getAccessToken());
        assertEquals("new-refresh", response.getRefreshToken());
        verify(refreshTokenSessionService).consume(user, "old-refresh");
        verify(refreshTokenSessionService).issue(user);
        assertOnlyOutcome("carenest.auth.token.refresh", "success");
    }

    @Test
    void refreshToken_rejectsSessionAlreadyConsumed() {
        User user = user("patient@example.com");
        when(jwtService.extractUsername("old-refresh")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("old-refresh", user)).thenReturn(true);
        when(refreshTokenSessionService.consume(user, "old-refresh")).thenReturn(false);

        assertThrows(BadRequestException.class, () -> authService.refreshToken("old-refresh"));
        verify(refreshTokenSessionService, never()).issue(user);
        assertOnlyOutcome("carenest.auth.token.refresh", "rejected");
    }

    @Test
    void logout_consumesCurrentRefreshSession() {
        User user = user("patient@example.com");
        when(jwtService.extractUsername("refresh-token")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("refresh-token", user)).thenReturn(true);
        when(refreshTokenSessionService.consume(user, "refresh-token")).thenReturn(true);

        authService.logout("refresh-token");

        verify(refreshTokenSessionService).consume(user, "refresh-token");
        assertOnlyOutcome("carenest.auth.token.logout", "success");
    }

    @Test
    void login_success_recordsSuccessMetric() {
        LoginRequest request = loginRequest("password123");
        User user = user("patient@example.com");
        user.setId(42L);
        HealthProfile profile = HealthProfile.builder().user(user).fullName("Patient User").build();
        profile.setId(100L);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("access-token");
        when(refreshTokenSessionService.issue(user)).thenReturn("refresh-token");
        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(42L))
                .thenReturn(Optional.of(profile));
        when(userMapper.toUserInfoResponse(user)).thenReturn(new UserInfoResponse());

        AuthResponse response = authService.login(request);

        assertEquals("access-token", response.getAccessToken());
        assertEquals("refresh-token", response.getRefreshToken());
        assertOnlyOutcome("carenest.auth.password.login", "success");
    }

    @Test
    void login_authenticationException_recordsRejectedAndRethrowsSameInstance() {
        LoginRequest request = loginRequest("wrong-password");
        BadCredentialsException failure = new BadCredentialsException("Bad credentials");
        when(authenticationManager.authenticate(any())).thenThrow(failure);

        assertSame(failure, assertThrows(BadCredentialsException.class, () -> authService.login(request)));

        assertOnlyOutcome("carenest.auth.password.login", "rejected");
    }

    @Test
    void login_runtimeException_recordsErrorAndRethrowsSameInstance() {
        LoginRequest request = loginRequest("password123");
        IllegalStateException failure = new IllegalStateException("Authentication service unavailable");
        when(authenticationManager.authenticate(any())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> authService.login(request)));

        assertOnlyOutcome("carenest.auth.password.login", "error");
    }

    @Test
    void refreshToken_infrastructureFailure_recordsErrorAndRethrowsSameInstance() {
        User user = user("patient@example.com");
        IllegalStateException failure = new IllegalStateException("Refresh session store unavailable");
        when(jwtService.extractUsername("old-refresh")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("old-refresh", user)).thenReturn(true);
        when(refreshTokenSessionService.consume(user, "old-refresh")).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> authService.refreshToken("old-refresh")));

        assertOnlyOutcome("carenest.auth.token.refresh", "error");
    }

    @Test
    void refreshToken_malformedToken_recordsRejectedAndRethrowsSameInstance() {
        JwtException failure = new JwtException("malformed token");
        when(jwtService.extractUsername("malformed-refresh")).thenThrow(failure);

        assertSame(failure, assertThrows(JwtException.class,
                () -> authService.refreshToken("malformed-refresh")));

        assertOnlyOutcome("carenest.auth.token.refresh", "rejected");
    }

    @Test
    void logout_invalidToken_recordsRejected() {
        when(jwtService.extractUsername("malformed-token"))
                .thenThrow(new IllegalArgumentException("token detail"));

        BadRequestException failure = assertThrows(BadRequestException.class,
                () -> authService.logout("malformed-token"));

        assertEquals("Refresh token khong hop le", failure.getMessage());
        assertOnlyOutcome("carenest.auth.token.logout", "rejected");
    }

    @Test
    void logout_infrastructureFailure_recordsErrorAndRethrowsSameInstance() {
        User user = user("patient@example.com");
        IllegalStateException failure = new IllegalStateException("Refresh session store unavailable");
        when(jwtService.extractUsername("refresh-token")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("refresh-token", user)).thenReturn(true);
        when(refreshTokenSessionService.consume(user, "refresh-token")).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> authService.logout("refresh-token")));

        assertOnlyOutcome("carenest.auth.token.logout", "error");
    }

    @Test
    void login_metricFailure_doesNotChangeSuccessfulResponse() {
        LoginRequest request = loginRequest("password123");
        User user = user("patient@example.com");
        user.setId(42L);
        HealthProfile profile = HealthProfile.builder().user(user).fullName("Patient User").build();
        profile.setId(100L);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("access-token");
        when(refreshTokenSessionService.issue(user)).thenReturn("refresh-token");
        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(42L))
                .thenReturn(Optional.of(profile));
        when(userMapper.toUserInfoResponse(user)).thenReturn(new UserInfoResponse());
        doThrow(new IllegalStateException("registry unavailable"))
                .when(meterRegistry).counter(anyString(), any(String[].class));

        AuthResponse response = authService.login(request);

        assertEquals("access-token", response.getAccessToken());
        assertEquals("refresh-token", response.getRefreshToken());
    }

    @Test
    void loginWithGoogle_existingUser_recordsSuccess() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("valid-token");
        GoogleIdToken idToken = googleIdToken("google@example.com");
        AuthServiceImpl service = spy(authService);
        doReturn(idToken).when(service).verifyGoogleIdToken("valid-token");

        User user = user("google@example.com");
        user.setId(42L);
        user.setAuthProvider(AuthProvider.GOOGLE);
        HealthProfile profile = HealthProfile.builder().user(user).fullName("Google User").build();
        profile.setId(100L);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("google-access-token");
        when(refreshTokenSessionService.issue(user)).thenReturn("google-refresh-token");
        when(healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(42L))
                .thenReturn(Optional.of(profile));
        when(userMapper.toUserInfoResponse(user)).thenReturn(new UserInfoResponse());

        AuthResponse response = service.loginWithGoogle(request);

        assertEquals("google-access-token", response.getAccessToken());
        assertEquals("google-refresh-token", response.getRefreshToken());
        assertOnlyOutcome("carenest.auth.google.login", "success");
    }

    @Test
    void loginWithGoogle_signatureFailure_isSanitizedAndRejected() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("invalid-token");
        AuthServiceImpl service = spy(authService);
        doThrow(new GeneralSecurityException("sensitive verifier detail"))
                .when(service).verifyGoogleIdToken("invalid-token");

        BadRequestException failure = assertThrows(BadRequestException.class,
                () -> service.loginWithGoogle(request));

        assertEquals("Không thể xác thực ID Token từ Google", failure.getMessage());
        assertOnlyOutcome("carenest.auth.google.login", "rejected");
    }

    @Test
    void loginWithGoogle_ioFailure_isSanitizedAndRecordsError() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("unavailable-token");
        AuthServiceImpl service = spy(authService);
        doThrow(new IOException("sensitive connection detail"))
                .when(service).verifyGoogleIdToken("unavailable-token");

        BadRequestException failure = assertThrows(BadRequestException.class,
                () -> service.loginWithGoogle(request));

        assertEquals("Không thể xác thực ID Token từ Google", failure.getMessage());
        assertOnlyOutcome("carenest.auth.google.login", "error");
    }

    @Test
    void loginWithGoogle_nullToken_recordsRejected() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("null-token");
        AuthServiceImpl service = spy(authService);
        doReturn(null).when(service).verifyGoogleIdToken("null-token");

        BadRequestException failure = assertThrows(BadRequestException.class,
                () -> service.loginWithGoogle(request));

        assertEquals("ID Token từ Google không hợp lệ", failure.getMessage());
        assertOnlyOutcome("carenest.auth.google.login", "rejected");
    }

    @Test
    void loginWithGoogle_nullEmail_recordsRejected() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("no-email-token");
        GoogleIdToken idToken = googleIdToken(null);
        AuthServiceImpl service = spy(authService);
        doReturn(idToken).when(service).verifyGoogleIdToken("no-email-token");

        BadRequestException failure = assertThrows(BadRequestException.class,
                () -> service.loginWithGoogle(request));

        assertEquals("ID Token không chứa thông tin email", failure.getMessage());
        assertOnlyOutcome("carenest.auth.google.login", "rejected");
    }

    @Test
    void loginWithGoogle_repositoryFailure_recordsErrorAndRethrowsSameInstance() throws Exception {
        GoogleLoginRequest request = googleLoginRequest("valid-token");
        GoogleIdToken idToken = googleIdToken("google@example.com");
        AuthServiceImpl service = spy(authService);
        doReturn(idToken).when(service).verifyGoogleIdToken("valid-token");
        IllegalStateException failure = new IllegalStateException("repository unavailable");
        when(userRepository.findByEmail("google@example.com")).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.loginWithGoogle(request)));

        assertOnlyOutcome("carenest.auth.google.login", "error");
    }

    private LoginRequest loginRequest(String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail("patient@example.com");
        request.setPassword(password);
        return request;
    }

    private GoogleLoginRequest googleLoginRequest(String idToken) {
        GoogleLoginRequest request = new GoogleLoginRequest();
        request.setIdToken(idToken);
        return request;
    }

    private GoogleIdToken googleIdToken(String email) {
        GoogleIdToken idToken = mock(GoogleIdToken.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        when(idToken.getPayload()).thenReturn(payload);
        return idToken;
    }

    private void assertOnlyOutcome(String metricName, String expectedOutcome) {
        assertEquals(1.0, countMetric(metricName, expectedOutcome));
        for (String outcome : new String[]{"success", "rejected", "error"}) {
            if (!outcome.equals(expectedOutcome)) {
                assertEquals(0.0, countMetric(metricName, outcome));
            }
        }
    }

    private double countMetric(String metricName, String outcome) {
        var counter = meterRegistry.find(metricName).tag("outcome", outcome).counter();
        return counter == null ? 0.0 : counter.count();
    }
}
