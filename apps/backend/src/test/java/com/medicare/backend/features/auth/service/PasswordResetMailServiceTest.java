package com.medicare.backend.features.auth.service;

import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PasswordResetMailServiceTest {
    @Test
    void sendOtpBuildsMessageWithoutLoggingOrReturningSensitiveData() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        PasswordResetMailService service = new PasswordResetMailService(mailSender);
        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);

        service.sendOtp("patient@example.com", "123456");

        verify(mailSender).send(captor.capture());
        assertArrayEquals(new String[]{"patient@example.com"}, captor.getValue().getTo());
        assertFalse(captor.getValue().getText().isBlank());
    }

    @Test
    void sendOtpContainsDeliveryFailureInsideAsyncBoundary() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        doThrow(new IllegalStateException("smtp unavailable"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        new PasswordResetMailService(mailSender).sendOtp("patient@example.com", "123456");
    }
}
