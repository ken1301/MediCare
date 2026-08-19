package com.carenest.backend.features.auth.controller;

import com.carenest.backend.features.auth.dto.request.ForgotPasswordRequest;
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
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setEmail("unknown@example.com");
        when(httpRequest.getRemoteAddr()).thenReturn("192.0.2.10");

        var response = new AuthController(authService).forgotPassword(request, httpRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertEquals(
                "Nếu email tồn tại, mã OTP sẽ được gửi đến địa chỉ đó.",
                response.getBody().getMessage()
        );
        verify(authService).forgotPassword(request);
    }
}
