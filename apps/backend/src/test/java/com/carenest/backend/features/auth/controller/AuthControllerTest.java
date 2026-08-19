package com.carenest.backend.features.auth.controller;

import com.carenest.backend.features.auth.dto.request.ForgotPasswordRequest;
import com.carenest.backend.features.auth.dto.request.LoginRequest;
import com.carenest.backend.features.auth.service.AuthRateLimitService;
import com.carenest.backend.features.auth.service.AuthRateLimitService.Operation;
import com.carenest.backend.features.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest {
    @Test
    void forgotPasswordReturnsNonEnumeratingSuccessMessage() {
        AuthService authService = mock(AuthService.class);
        AuthRateLimitService rateLimitService = mock(AuthRateLimitService.class);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("unknown@example.com");
        when(httpRequest.getRemoteAddr()).thenReturn("192.0.2.10");

        var response = new AuthController(authService, rateLimitService).forgotPassword(request, httpRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertEquals(
                "Nếu email tồn tại, mã OTP sẽ được gửi đến địa chỉ đó.",
                response.getBody().getMessage()
        );
        verify(rateLimitService).enforce(Operation.FORGOT_PASSWORD, "192.0.2.10", "unknown@example.com");
        verify(authService).forgotPassword(request);
    }

    @Test
    void loginUsesContainerResolvedRemoteAddressInsteadOfSpoofableHeaders() {
        AuthService authService = mock(AuthService.class);
        AuthRateLimitService rateLimitService = mock(AuthRateLimitService.class);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        LoginRequest request = new LoginRequest();
        request.setEmail("patient@example.com");
        request.setPassword("secret-password");
        when(httpRequest.getRemoteAddr()).thenReturn("198.51.100.25");
        when(httpRequest.getHeader("X-Forwarded-For")).thenReturn("203.0.113.99");

        new AuthController(authService, rateLimitService).login(request, httpRequest);

        verify(rateLimitService).enforce(Operation.LOGIN, "198.51.100.25", "patient@example.com");
        verify(authService).login(request);
    }
}
