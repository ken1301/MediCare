package com.medicare.backend.features.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordResetMailService {
    private final JavaMailSender mailSender;

    @Async("passwordResetTaskExecutor")
    public void sendOtp(String email, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(email);
            message.setSubject("[MediCare] Mã OTP xác nhận đặt lại mật khẩu");
            message.setText("Chào bạn,\n\n" +
                    "Bạn đã yêu cầu đặt lại mật khẩu cho tài khoản MediCare.\n" +
                    "Mã OTP của bạn là: " + otp + "\n" +
                    "Mã này có hiệu lực trong vòng 5 phút. Vui lòng không chia sẻ mã này.\n\n" +
                    "Thân mến,\n" +
                    "Đội ngũ MediCare");
            mailSender.send(message);
        } catch (RuntimeException ex) {
            log.warn("Password reset OTP delivery failed");
        }
    }
}
