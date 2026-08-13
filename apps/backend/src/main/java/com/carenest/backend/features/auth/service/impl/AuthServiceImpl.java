package com.carenest.backend.features.auth.service.impl;

import com.carenest.backend.config.security.JwtService;
import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.core.exception.DuplicateResourceException;
import com.carenest.backend.core.exception.ResourceNotFoundException;
import com.carenest.backend.features.auth.dto.request.LoginRequest;
import com.carenest.backend.features.auth.dto.request.RegisterRequest;
import com.carenest.backend.features.auth.dto.response.AuthResponse;
import com.carenest.backend.features.auth.dto.response.UserInfoResponse;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.auth.enums.Gender;
import com.carenest.backend.features.auth.enums.Role;
import com.carenest.backend.features.auth.mapper.UserMapper;
import com.carenest.backend.features.auth.repository.UserRepository;
import com.carenest.backend.features.auth.service.AuthService;
import com.carenest.backend.features.auth.service.RefreshTokenSessionService;
import com.carenest.backend.features.healthprofile.entity.HealthProfile;
import com.carenest.backend.features.healthprofile.repository.HealthProfileRepository;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.carenest.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.carenest.backend.features.auth.dto.request.GoogleLoginRequest;
import com.carenest.backend.features.auth.dto.request.ResetPasswordRequest;
import com.carenest.backend.features.auth.enums.AuthProvider;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collections;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final String METRIC_PASSWORD_LOGIN = "carenest.auth.password.login";
    private static final String METRIC_TOKEN_REFRESH = "carenest.auth.token.refresh";
    private static final String METRIC_TOKEN_LOGOUT = "carenest.auth.token.logout";
    private static final String METRIC_GOOGLE_LOGIN = "carenest.auth.google.login";
    private static final String TAG_OUTCOME = "outcome";
    private static final String OUTCOME_SUCCESS = "success";
    private static final String OUTCOME_REJECTED = "rejected";
    private static final String OUTCOME_ERROR = "error";

    private final UserRepository userRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserMapper userMapper;
    private final JavaMailSender mailSender;
    private final RedisTemplate<String, Object> redisTemplate;
    private final RefreshTokenSessionService refreshTokenSessionService;
    private final MeterRegistry meterRegistry;

    @Value("${app.google.client-id}")
    private String googleClientId;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("Account", "email", request.getEmail());
        }

        User user = userMapper.toEntity(request);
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
            String email = request.getEmail() != null ? request.getEmail().trim() : null;

            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            email,
                            request.getPassword()
                    )
            );

            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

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
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        return userMapper.toUserInfoResponse(user);
    }

    @Override
    public AuthResponse refreshToken(String refreshToken) {
        try {
            String userEmail = jwtService.extractUsername(refreshToken);
            if (userEmail != null) {
                User user = userRepository.findByEmail(userEmail)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
                if (jwtService.isTokenValid(refreshToken, user)) {
                    if (!refreshTokenSessionService.consume(user, refreshToken)) {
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
        } catch (BadRequestException | ResourceNotFoundException | JwtException | IllegalArgumentException ex) {
            recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_REJECTED);
            throw ex;
        } catch (RuntimeException ex) {
            recordMetric(METRIC_TOKEN_REFRESH, OUTCOME_ERROR);
            throw ex;
        }
    }

    @Override
    public void logout(String refreshToken) {
        try {
            final String userEmail;
            try {
                userEmail = jwtService.extractUsername(refreshToken);
            } catch (RuntimeException ex) {
                throw new BadRequestException("Refresh token khong hop le");
            }

            User user = userRepository.findByEmail(userEmail)
                    .orElseThrow(() -> new BadRequestException("Refresh token khong hop le"));
            if (!jwtService.isTokenValid(refreshToken, user)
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
    public UserInfoResponse updateCurrentUser(
            com.carenest.backend.features.auth.dto.request.UpdateUserRequest request) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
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

    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail() != null ? request.getEmail().trim() : null;
        if (email == null) {
            throw new BadRequestException("Email không được để trống");
        }

        if (!userRepository.existsByEmail(email)) {
            throw new ResourceNotFoundException("Không tìm thấy tài khoản với email này");
        }

        String otp = generateOtp();
        redisTemplate.opsForValue().set("otp:" + email, otp, Duration.ofMinutes(5));

        try {
            sendOtpEmail(email, otp);
        } catch (Exception e) {
            throw new BadRequestException("Không thể gửi email OTP. Vui lòng thử lại sau.");
        }
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String email = request.getEmail() != null ? request.getEmail().trim() : null;
        if (email == null) {
            throw new BadRequestException("Email không được để trống");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Mật khẩu xác nhận không khớp");
        }

        String cachedOtp = (String) redisTemplate.opsForValue().get("otp:" + email);
        if (cachedOtp == null) {
            throw new BadRequestException("Mã OTP đã hết hạn hoặc không tồn tại. Vui lòng yêu cầu mã mới.");
        }

        if (!cachedOtp.equals(request.getOtp().trim())) {
            throw new BadRequestException("Mã OTP không chính xác");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenSessionService.revokeAll(user);

        redisTemplate.delete("otp:" + email);
    }

    @Override
    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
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
            email = payload.getEmail();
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

    private void sendOtpEmail(String email, String otp) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("[MediCare] Mã OTP xác nhận đặt lại mật khẩu");
        message.setText("Chào bạn,\n\n" +
                "Bạn đã yêu cầu đặt lại mật khẩu cho tài khoản MediCare.\n" +
                "Mã OTP của bạn là: " + otp + "\n" +
                "Mã này có hiệu lực trong vòng 5 phút. Vui lòng không chia sẻ mã này với bất kỳ ai.\n\n" +
                "Thân mến,\n" +
                "Đội ngũ MediCare");
        mailSender.send(message);
    }

    private AuthResponse buildAuthResponse(User user, String jwtToken, String refreshToken, HealthProfile stub) {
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
