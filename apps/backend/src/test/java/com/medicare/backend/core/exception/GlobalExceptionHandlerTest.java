package com.medicare.backend.core.exception;

import com.medicare.backend.core.api.ApiResponse;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleOptimisticLockingFailure_returnsConflictStatus() {
        ObjectOptimisticLockingFailureException ex = new ObjectOptimisticLockingFailureException("HealthProfile", 1L);
        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLockingFailure(ex);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dữ liệu đã bị thay đổi bởi người dùng khác. Vui lòng tải lại trang và thử lại.", response.getBody().getMessage());
    }

    @Test
    void handleOptimisticLockException_returnsConflictStatus() {
        OptimisticLockException ex = new OptimisticLockException("Optimistic lock failed");
        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLockingFailure(ex);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dữ liệu đã bị thay đổi bởi người dùng khác. Vui lòng tải lại trang và thử lại.", response.getBody().getMessage());
    }

    @Test
    void handleRateLimitExceeded_returnsTooManyRequests() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleRateLimitExceeded(
                new RateLimitExceededException("Try later")
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Try later", response.getBody().getMessage());
    }
}
