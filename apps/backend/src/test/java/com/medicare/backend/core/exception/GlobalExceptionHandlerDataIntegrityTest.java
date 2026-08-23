package com.medicare.backend.core.exception;

import com.medicare.backend.core.api.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GlobalExceptionHandlerDataIntegrityTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void uniqueConstraintViolationReturnsConflictWithoutDatabaseDetails() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "duplicate key value violates unique constraint ux_secret_name",
                new SQLException("duplicate key value violates unique constraint ux_secret_name", "23505"));

        ResponseEntity<ApiResponse<Void>> response = handler.handleDataIntegrityViolation(ex);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Du lieu da ton tai. Vui long kiem tra lai.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("ux_secret_name"));
    }

    @Test
    void nonUniqueIntegrityViolationRemainsGenericServerError() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "insert or update violates foreign key constraint fk_user_id",
                new SQLException("foreign key violation", "23503"));

        ResponseEntity<ApiResponse<Void>> response = handler.handleDataIntegrityViolation(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Đã có lỗi xảy ra. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("foreign key"));
        assertFalse(response.getBody().getMessage().contains("fk_user_id"));
    }

    @Test
    void integrityViolationWithoutSqlStateDoesNotThrow() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException("database connection leaked sensitive table secrets");

        ResponseEntity<ApiResponse<Void>> response = handler.handleDataIntegrityViolation(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Đã có lỗi xảy ra. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("secrets"));
    }
}
