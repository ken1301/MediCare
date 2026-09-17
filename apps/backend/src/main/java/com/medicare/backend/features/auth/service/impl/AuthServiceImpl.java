package com.medicare.backend.features.auth.service.impl;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import com.medicare.backend.core.security.AuthenticationContext;
import com.medicare.backend.features.auth.dto.request.LoginRequest;
import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;
import com.medicare.backend.features.auth.dto.request.RegisterRequest;
import com.medicare.backend.features.auth.dto.request.UpdateUserRequest;
import com.medicare.backend.features.auth.dto.response.AuthResponse;
import com.medicare.backend.features.auth.dto.response.UserInfoResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.mapper.UserMapper;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.auth.service.AuthService;
import com.medicare.backend.features.auth.service.AccountDeletionService;
import com.medicare.backend.features.auth.service.PasswordResetMailService;
import com.medicare.backend.features.auth.service.RefreshTokenSessionService;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medicare.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.medicare.backend.features.auth.dto.request.GoogleLoginRequest;
import com.medicare.backend.features.auth.dto.request.ResetPasswordRequest;
import com.medicare.backend.features.auth.enums.AuthProvider;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static com.medicare.backend.features.auth.support.EmailCanonicalizer.canonicalize;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final String METRIC_PASSWORD_LOGIN = "medicare.auth.password.login";
    private static final String METRIC_TOKEN_REFRESH = "medicare.auth.token.refresh";
    private static final String METRIC_TOKEN_LOGOUT = "medicare.auth.token.logout";
    private static final String METRIC_GOOGLE_LOGIN = "medicare.auth.google.login";
    private static final String TAG_OUTCOME = "outcome";
    private static final String OUTCOME_SUCCESS = "success";
    private static final String OUTCOME_REJECTED = "rejected";
    private static final String OUTCOME_ERROR = "error";
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration OTP_REQUEST_COOLDOWN = Duration.ofMinutes(1);
    private static final Duration OTP_REQUEST_WINDOW = Duration.ofHours(1);
    private static final int MAX_OTP_REQUESTS_PER_WINDOW = 5;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int MAX_EMAIL_LENGTH = 255;
    private static final int MAX_FULL_NAME_LENGTH = 100;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MAX_AVATAR_URL_LENGTH = 500;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^(?=.*[0-9])\\+?[0-9\\s\\-\\(\\)]{7,20}$");

    private final UserRepository userRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserMapper userMapper;
    private final PasswordResetMailService passwordResetMailService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final RedisAtomicCounter redisAtomicCounter;
    private final RefreshTokenSessionService refreshTokenSessionService;
    private final AccountDeletionService accountDeletionService;
    private final MeterRegistry meterRegistry;

    @Value("${app.google.client-id}")
    private String googleClientId;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request == null) {
            throw new BadRequestException("Register request is required");
        }
        validateRegisterPayload(request);
        String email = canonicalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Account", "email", email);
        }

        User user = userMapper.toEntity(request);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.USER);
        user.setIsActive(true);
        user.setIsVerified(false); // Can trigger email verification logic later
        user.setAuthProvider(AuthProvider.LOCAL);

        user = userRepository.save(user);

        HealthProfile stub = HealthProfile.builder()
                .user(user)
                .fullName(user.getFullName() != null ? user.getFullName() : user.getEmail())
                .gender(null)
                .dateOfBirth(null)
                .isChild(false)
                .build();
        stub = healthProfileRepository.save(stub);

        var jwtToken = jwtService.generateToken(user);
        var refreshToken = refreshTokenSessionService.issue(user);

        return buildAuthResponse(user, jwtToken, refreshToken, stub);
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        try {
            if (request == null) {
                throw new BadRequestException("Login request is required");
            }
            String email = canonicalize(request.getEmail());

            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            email,
                            request.getPassword()
                    )
            );

            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

            // V1 policy: email verification is informational and does not gate login.

            var jwtToken = jwtService.generateToken(user);
            var refreshToken = refreshTokenSessionService.issue(user);
            AuthResponse response = buildAuthResponse(user, jwtToken, refreshToken, null);
            recordMetric(METRIC_PASSWORD_LOGIN, OUTCOME_SUCCESS);
            return response;
        } catch (AuthenticationException ex) {
            recordMetric(METRIC_PASSWORD_LOGIN, OUTCOME_REJECTED);
            throw ex;
        } catch (RuntimeException ex) {
            recordMetric(METRIC_PASSWORD_LOGIN, OUTCOME_ERROR);
            throw ex;
        }
    }

    @Override
    public UserInfoResponse getCurrentUser() {
        String email = canonicalize(AuthenticationContext.requireName());
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        return userMapper.toUserInfoResponse(user);
    }

    @Override
    public void deleteCurrentUser(DeleteAccountRequest request) {
        accountDeletionService.deleteCurrentUser(request);
    }

    @Override
    public AuthResponse refreshToken(String refreshToken) {
        try {
            if (refreshToken == null || refreshToken.isBlank()) {
                throw new BadRequestException("Refresh token khong hop le");
            }
            String userEmail = canonicalize(jwtService.extractUsername(refreshToken));
            if (userEmail != null) {
                User user = userRepository.findByEmail(userEmail)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
                if (!isAccountAllowed(user)) {
                    refreshTokenSessionService.revokeAll(user);
                    throw new BadRequestException("Refresh token khong hop le");
                }
                if (jwtService.isRefreshTokenValid(refreshToken, user)) {
                    if (!refreshTokenSessionService.consume(user, refreshToken)) {
                        refreshTokenSessionService.revokeAll(user);
                        throw new BadRequestException("Refresh token khong hop le");
                    }
                    var accessToken = jwtService.generateToken(user);
                    var rotatedRefreshToken = refreshTokenSessionService.issue(user);
                    AuthResponse response = buildAuthResponse(user, accessToken, rotatedRefreshToken, null);
                    recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_SUCCESS);
                    return response;
                }
            }
            throw new BadRequestException("Refresh token khong hop le");
        } catch (BadRequestException ex) {
            recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_REJECTED);
            throw ex;
        } catch (ResourceNotFoundException | JwtException | IllegalArgumentException ex) {
            recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_REJECTED);
            throw new BadRequestException("Refresh token khong hop le");
        } catch (RuntimeException ex) {
            recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_ERROR);
            throw ex;
        }
    }

    private boolean isAccountAllowed(User user) {
        return user.isEnabled()
                && user.isAccountNonLocked()
                && user.isAccountNonExpired()
                && user.isCredentialsNonExpired();
    }

    @Override
    public void logout(String refreshToken) {
        try {
            if (refreshToken == null || refreshToken.isBlank()) {
                throw new BadRequestException("Refresh token khong hop le");
            }
            final String userEmail;
            try {
                userEmail = canonicalize(jwtService.extractUsername(refreshToken));
            } catch (RuntimeException ex) {
                throw new BadRequestException("Refresh token khong hop le");
            }

            User user = userRepository.findByEmail(userEmail)
                    .orElseThrow(() -> new BadRequestException("Refresh token khong hop le"));
            if (!jwtService.isRefreshTokenValid(refreshToken, user)
                    || !refreshTokenSessionService.consume(user, refreshToken)) {
                throw new BadRequestException("Refresh token khong hop le");
            }

            recordMetric(METRIC_TOKEN_LOGOUT, OUTCOME_SUCCESS);
        } catch (BadRequestException ex) {
            recordMetric(METRIC_TOKEN_LOGOUT, OUTCOME_REJECTED);
            throw ex;
        } catch (RuntimeException ex) {
            recordMetric(METRIC_TOKEN_LOGOUT, OUTCOME_ERROR);
            throw ex;
        }
    }

    private void recordMetric(String metricName, String outcome) {
        try {
            meterRegistry.counter(metricName, TAG_OUTCOME, outcome).increment();
        } catch (RuntimeException metricException) {
            log.debug("Failed to record auth metric");
        }
    }

    @Override
    @Transactional
    public UserInfoResponse updateCurrentUser(UpdateUserRequest request) {
        if (request == null) {
            throw new BadRequestException("User update request is required");
        }
        validateUpdatePayload(request);
        String email = canonicalize(AuthenticationContext.requireName());
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        user.setFullName(request.getFullName());
        user.setPhone(request.getPhone());
        user.setDateOfBirth(request.getDateOfBirth());

        if (request.getGender() != null) {
            try {
                user.setGender(Gender.valueOf(request.getGender().trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Gioi tinh khong hop le");
            }
        }

        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl());
        }

        User savedUser = userRepository.save(user);

        // Sync personal health profile avatar and name if it exists
        healthProfileRepository.findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(user.getId())
                .ifPresent(profile -> {
                    profile.setFullName(request.getFullName());
                    profile.setDateOfBirth(request.getDateOfBirth());
                    if (request.getGender() != null) {
                        try {
                            profile.setGender(Gender.valueOf(request.getGender().trim().toUpperCase(Locale.ROOT)));
                        } catch (IllegalArgumentException ignored) {}
                    }
                    if (request.getAvatarUrl() != null) {
                        profile.setAvatarUrl(request.getAvatarUrl());
                    }
                    healthProfileRepository.save(profile);
                });

        return userMapper.toUserInfoResponse(savedUser);
    }

    private void validateRegisterPayload(RegisterRequest request) {
        String email = request.getEmail();
        if (email == null || email.isBlank() || email.length() > MAX_EMAIL_LENGTH
                || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new BadRequestException("Email không hợp lệ");
        }
        if (request.getPassword() == null || request.getPassword().length() < 6) {
            throw new BadRequestException("Mật khẩu phải có ít nhất 6 ký tự");
        }
        validateFullName(request.getFullName());
        validatePhone(request.getPhoneNumber());
    }

    private void validateUpdatePayload(UpdateUserRequest request) {
        validateFullName(request.getFullName());
        validatePhone(request.getPhone());
        if (request.getAvatarUrl() != null && request.getAvatarUrl().length() > MAX_AVATAR_URL_LENGTH) {
            throw new BadRequestException("Đường dẫn ảnh đại diện không được vượt quá "
                    + MAX_AVATAR_URL_LENGTH + " ký tự");
        }
        if (request.getDateOfBirth() != null && request.getDateOfBirth().isAfter(java.time.LocalDate.now())) {
            throw new BadRequestException("Ngày sinh không được nằm trong tương lai");
        }
    }

    private void validateFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            throw new BadRequestException("Họ và tên không được để trống");
        }
        if (fullName.length() > MAX_FULL_NAME_LENGTH) {
            throw new BadRequestException("Họ và tên không được vượt quá " + MAX_FULL_NAME_LENGTH + " ký tự");
        }
    }

    private void validatePhone(String phone) {
        if (phone == null || phone.isEmpty()) {
            return;
        }
        if (phone.length() > MAX_PHONE_LENGTH || !PHONE_PATTERN.matcher(phone).matches()) {
            throw new BadRequestException("Số điện thoại không đúng định dạng");
        }
    }

    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        if (request == null) {
            throw new BadRequestException("Forgot password request is required");
        }
        String email = canonicalize(request.getEmail());
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email không được để trống");
        }

        enforceOtpRequestLimit(email);
        if (!userRepository.existsByEmail(email)) {
            return;
        }

        String otp = generateOtp();
        String otpKey = otpKeyFor(email);
        String attemptsKey = otpAttemptsKeyFor(email);
        redisTemplate.opsForValue().set(otpKey, passwordEncoder.encode(otp), OTP_TTL);
        redisTemplate.delete(attemptsKey);

        try {
            passwordResetMailService.sendOtp(email, otp);
        } catch (Exception e) {
            redisTemplate.delete(List.of(otpKey, attemptsKey));
            log.warn("Password reset OTP could not be queued");
        }
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (request == null) {
            throw new BadRequestException("Reset password request is required");
        }
        String email = canonicalize(request.getEmail());
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email không được để trống");
        }
        if (request.getOtp() == null || request.getOtp().isBlank()
                || request.getNewPassword() == null || request.getNewPassword().isBlank()
                || request.getConfirmPassword() == null || request.getConfirmPassword().isBlank()) {
            throw new BadRequestException("Thông tin đặt lại mật khẩu không hợp lệ");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Mật khẩu xác nhận không khớp");
        }

        String otpKey = otpKeyFor(email);
        String attemptsKey = otpAttemptsKeyFor(email);
        Object cachedOtp = redisTemplate.opsForValue().get(otpKey);
        if (!(cachedOtp instanceof String encodedOtp)) {
            throw new BadRequestException("Mã OTP đã hết hạn hoặc không tồn tại. Vui lòng yêu cầu mã mới.");
        }

        if (!passwordEncoder.matches(request.getOtp().trim(), encodedOtp)) {
            registerFailedOtpAttempt(otpKey, attemptsKey);
            throw new BadRequestException("Mã OTP không chính xác");
        }

        if (!Boolean.TRUE.equals(redisTemplate.delete(otpKey))) {
            throw new BadRequestException("Mã OTP đã hết hạn hoặc đã được sử dụng.");
        }
        redisTemplate.delete(attemptsKey);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenSessionService.revokeAll(user);
    }

    @Override
    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        if (request == null) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_REJECTED);
            throw new BadRequestException("Google login request is required");
        }
        GoogleIdToken idToken;
        try {
            idToken = verifyGoogleIdToken(request.getIdToken());
        } catch (GeneralSecurityException ex) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_REJECTED);
            throw new BadRequestException("Không thể xác thực ID Token từ Google");
        } catch (IOException | RuntimeException ex) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_ERROR);
            throw new BadRequestException("Không thể xác thực ID Token từ Google");
        }

        if (idToken == null) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_REJECTED);
            throw new BadRequestException("ID Token từ Google không hợp lệ");
        }

        GoogleIdToken.Payload payload;
        String email;
        try {
            payload = idToken.getPayload();
            email = canonicalize(payload.getEmail());
        } catch (RuntimeException ex) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_ERROR);
            throw ex;
        }
        if (email == null) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_REJECTED);
            throw new BadRequestException("ID Token không chứa thông tin email");
        }

        try {
            HealthProfile stubToReturn = null;
            User user = userRepository.findByEmail(email).orElse(null);
            if (user == null) {
                String name = (String) payload.get("name");
                String pictureUrl = (String) payload.get("picture");

                user = User.builder()
                        .email(email)
                        .fullName(name != null && !name.isBlank() ? name : "Người dùng MediCare")
                        .avatarUrl(pictureUrl)
                        .authProvider(AuthProvider.GOOGLE)
                        .role(Role.USER)
                        .isActive(true)
                        .isVerified(true)
                        .build();
                user = userRepository.save(user);

                HealthProfile stub = HealthProfile.builder()
                        .user(user)
                        .fullName(user.getFullName() != null ? user.getFullName() : user.getEmail())
                        .gender(null)
                        .dateOfBirth(null)
                        .isChild(false)
                        .build();
                stub = healthProfileRepository.save(stub);
                stubToReturn = stub;
            } else if (user.getAuthProvider() == null || user.getAuthProvider() == AuthProvider.LOCAL) {
                user.setAuthProvider(AuthProvider.GOOGLE);
                user = userRepository.save(user);
            }

            var jwtToken = jwtService.generateToken(user);
            var refreshToken = refreshTokenSessionService.issue(user);

            AuthResponse response = buildAuthResponse(user, jwtToken, refreshToken, stubToReturn);
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_SUCCESS);
            return response;
        } catch (RuntimeException ex) {
            recordMetric(METRIC_GOOGLE_LOGIN, OUTCOME_ERROR);
            throw ex;
        }
    }

    GoogleIdToken verifyGoogleIdToken(String rawIdToken) throws GeneralSecurityException, IOException {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), new GsonFactory())
                .setAudience(Collections.singletonList(googleClientId))
                .build();
        return verifier.verify(rawIdToken);
    }

    private String generateOtp() {
        SecureRandom random = new SecureRandom();
        int num = 100000 + random.nextInt(900000);
        return String.valueOf(num);
    }

    private void enforceOtpRequestLimit(String email) {
        Boolean cooldownStarted = redisTemplate.opsForValue().setIfAbsent(
                otpCooldownKeyFor(email),
                "1",
                OTP_REQUEST_COOLDOWN
        );
        if (!Boolean.TRUE.equals(cooldownStarted)) {
            throw new RateLimitExceededException("Vui lòng chờ trước khi yêu cầu mã OTP mới.");
        }

        long requestCount = redisAtomicCounter.increment(otpRequestCountKeyFor(email), OTP_REQUEST_WINDOW);
        if (requestCount > MAX_OTP_REQUESTS_PER_WINDOW) {
            throw new RateLimitExceededException("Bạn đã yêu cầu quá nhiều mã OTP. Vui lòng thử lại sau.");
        }
    }

    private void registerFailedOtpAttempt(String otpKey, String attemptsKey) {
        long failedAttempts = redisAtomicCounter.increment(attemptsKey, OTP_TTL);
        if (failedAttempts >= MAX_OTP_ATTEMPTS) {
            redisTemplate.delete(List.of(otpKey, attemptsKey));
            throw new RateLimitExceededException("Mã OTP đã bị khóa do nhập sai quá nhiều lần.");
        }
    }

    private String otpKeyFor(String email) {
        return "auth:password-reset:otp:" + hashIdentifier(email);
    }

    private String otpAttemptsKeyFor(String email) {
        return "auth:password-reset:attempts:" + hashIdentifier(email);
    }

    private String otpCooldownKeyFor(String email) {
        return "auth:password-reset:cooldown:" + hashIdentifier(email);
    }

    private String otpRequestCountKeyFor(String email) {
        return "auth:password-reset:requests:" + hashIdentifier(email);
    }

    private String hashIdentifier(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private AuthResponse buildAuthResponse(User user, String jwtToken, String refreshToken, HealthProfile stub) {
        if (jwtToken == null || jwtToken.isBlank() || refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalStateException("Authentication token generation failed");
        }

        HealthProfile profile = stub != null ? stub : healthProfileRepository
                .findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(user.getId())
                .orElse(null);

        boolean isNonPatient = user.getRole() == Role.DOCTOR || user.getRole() == Role.ADMIN;
        if (profile == null) {
            profile = HealthProfile.builder()
                    .user(user)
                    .fullName(user.getFullName() != null ? user.getFullName() : user.getEmail())
                    .gender(null)
                    .dateOfBirth(null)
                    .isChild(false)
                    .build();
            profile = healthProfileRepository.save(profile);
        }

        Long profileId = profile != null ? profile.getId() : null;
        // DOCTOR and ADMIN don't have a personal HealthProfile and don't need ProfileSetup
        Boolean isComplete = isNonPatient || (profile != null && profile.getDateOfBirth() != null && profile.getGender() != null);

        return AuthResponse.builder()
                .accessToken(jwtToken)
                .refreshToken(refreshToken)
                .user(userMapper.toUserInfoResponse(user))
                .profileId(profileId)
                .isProfileComplete(isComplete)
                .build();
    }
}
