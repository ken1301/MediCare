package com.medicare.backend.core.exception;

import com.medicare.backend.core.api.ApiResponse;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleMethodNotSupported_returnsMethodNotAllowedWithAllowHeader() {
        HttpRequestMethodNotSupportedException ex =
                new HttpRequestMethodNotSupportedException("GET", java.util.List.of("POST"));
        ResponseEntity<ApiResponse<Void>> response = handler.handleMethodNotSupported(ex);

        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
        assertEquals(java.util.Set.of(HttpMethod.POST), response.getHeaders().getAllow());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Phương thức yêu cầu không được hỗ trợ.", response.getBody().getMessage());
    }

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
    void handleRateLimitExceeded_returnsTooManyRequestsAndMasksInternalDetails() {
        String internalOperationText = "Rate limit 5/min exceeded for IP 10.0.0.1";
        ResponseEntity<ApiResponse<Void>> response = handler.handleRateLimitExceeded(
                new RateLimitExceededException(internalOperationText)
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Bạn đã thực hiện quá nhiều yêu cầu. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains(internalOperationText));
        assertFalse(response.getBody().getMessage().contains("10.0.0.1"));
    }

    @Test
    void handleUpstreamService_usesFixedSafeMessageAndMasksDetails() {
        String sensitiveMessage = "Connection refused to http://internal-service.local:8080/v1/api?token=secret123";
        ResponseEntity<ApiResponse<Void>> response = handler.handleUpstreamService(
                new UpstreamServiceException(sensitiveMessage)
        );

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dịch vụ tạm thời không khả dụng. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("internal-service"));
        assertFalse(response.getBody().getMessage().contains("secret123"));
    }

    @Test
    void handleDependencyUnavailable_returnsServiceUnavailableAndMasksDetails() {
        String sensitiveMessage = "Redis connection refused at redis://:secret@internal-cache:6379";
        ResponseEntity<ApiResponse<Void>> response = handler.handleDependencyUnavailable(
                new DependencyUnavailableException(sensitiveMessage, new RuntimeException(sensitiveMessage))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dịch vụ tạm thời không khả dụng. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("secret"));
        assertFalse(response.getBody().getMessage().contains("internal-cache"));
    }

    @Test
    void handleClientPayloadError_returnsBadRequestWithoutInternalDetails() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleClientPayloadError(
                new MissingServletRequestParameterException("page", "int")
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dữ liệu yêu cầu không đúng định dạng.", response.getBody().getMessage());
    }

    @Test
    void handleClientPayloadError_mapsUnsupportedMediaTypeToBadRequest() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleClientPayloadError(
                new HttpMediaTypeNotSupportedException("application/x-www-form-urlencoded")
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Dữ liệu yêu cầu không đúng định dạng.", response.getBody().getMessage());
    }

    @Test
    void handleNoResourceFound_returnsNotFoundWithoutInternalDetails() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleNoResourceFound(
                new NoResourceFoundException(HttpMethod.GET, "/groups")
        );

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Không tìm thấy tài nguyên yêu cầu.", response.getBody().getMessage());
    }

    @Test
    void handleGeneral_masksExceptionDetailsAndReturnsGenericError() {
        String sensitiveDetails = "Failed connecting to postgresql://admin:p@ssword@10.0.0.5:5432/medicare";
        ResponseEntity<ApiResponse<Void>> response = handler.handleGeneral(
                new RuntimeException(sensitiveDetails)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Đã có lỗi xảy ra. Vui lòng thử lại sau.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("admin"));
        assertFalse(response.getBody().getMessage().contains("10.0.0.5"));
    }

    @Test
    void handleNotFound_usesFixedSafeMessageAndMasksDetails() {
        String sensitiveMessage = "Resource User not found with id: 42, email: user@example.com, familyJoinCode: JOIN123, healthProfileId: HP99, path: /private/media/file.pdf";
        ResponseEntity<ApiResponse<Void>> response = handler.handleNotFound(
                new ResourceNotFoundException(sensitiveMessage)
        );

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Không tìm thấy tài nguyên yêu cầu.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("42"));
        assertFalse(response.getBody().getMessage().contains("user@example.com"));
        assertFalse(response.getBody().getMessage().contains("JOIN123"));
        assertFalse(response.getBody().getMessage().contains("HP99"));
        assertFalse(response.getBody().getMessage().contains("/private/media/file.pdf"));
    }

    @Test
    void handleDuplicate_showsAMessageWrittenForTheUser() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleDuplicate(
                DuplicateResourceException.forUser("Đơn này đã được lưu."));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Đơn này đã được lưu.", response.getBody().getMessage());
    }

    @Test
    void handleDuplicate_usesFixedSafeMessageAndMasksDetails() {
        String sensitiveMessage = "User already exists with email: test@example.com, userId: 101, familyId: FAM202";
        ResponseEntity<ApiResponse<Void>> response = handler.handleDuplicate(
                new DuplicateResourceException(sensitiveMessage)
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Tài nguyên đã tồn tại.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("test@example.com"));
        assertFalse(response.getBody().getMessage().contains("101"));
        assertFalse(response.getBody().getMessage().contains("FAM202"));
    }

    @Test
    void handleBadRequest_preservesUserFacingMessage() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleBadRequest(
                new BadRequestException("Invalid format for email")
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Invalid format for email", response.getBody().getMessage());
    }

    @Test
    void handleBadRequest_masksInternalMessage() {
        String internalDetails = "Invalid media path /private/media/owner-42/file.pdf";
        ResponseEntity<ApiResponse<Void>> response = handler.handleBadRequest(
                BadRequestException.internal(internalDetails)
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Yêu cầu không hợp lệ.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("/private/media"));
        assertFalse(response.getBody().getMessage().contains("owner-42"));
    }

    @Test
    void handleBadRequest_usesBoundedFallbackForMissingExposedMessage() {
        ResponseEntity<ApiResponse<Void>> nullMessageResponse = handler.handleBadRequest(
                new BadRequestException(null)
        );
        ResponseEntity<ApiResponse<Void>> blankMessageResponse = handler.handleBadRequest(
                new BadRequestException("   ")
        );

        assertEquals("Yêu cầu không hợp lệ.", nullMessageResponse.getBody().getMessage());
        assertEquals("Yêu cầu không hợp lệ.", blankMessageResponse.getBody().getMessage());
    }

    @Test
    void handleValidation_usesBoundedFallbackForMissingFieldMessage() {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "profileName", null));
        bindingResult.addError(new FieldError("request", "gender", "   "));

        ResponseEntity<ApiResponse<Void>> response = handler.handleValidation(
                new MethodArgumentNotValidException((MethodParameter) null, bindingResult)
        );
        Map<?, ?> errors = (Map<?, ?>) response.getBody().getErrors();

        assertEquals("Dữ liệu trường không hợp lệ.", errors.get("profileName"));
        assertEquals("Dữ liệu trường không hợp lệ.", errors.get("gender"));
    }

    @Test
    void handleUnauthorized_usesFixedSafeMessage() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleUnauthorized(
                new UnauthorizedException("Token expired")
        );

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Vui lòng đăng nhập", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("Token expired"));
    }

    @Test
    void handleBadCredentials_returnsUnauthorizedStatus() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleBadCredentials(
                new org.springframework.security.authentication.BadCredentialsException("Bad credentials")
        );

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Email hoặc mật khẩu không đúng", response.getBody().getMessage());
    }

    @Test
    void handleLockedException_returnsForbiddenStatus() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleLockedException(
                new org.springframework.security.authentication.LockedException("Account locked")
        );

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Tài khoản của bạn đã bị khoá. Vui lòng liên hệ quản trị viên.", response.getBody().getMessage());
    }

    @Test
    void handleAccessDenied_returnsForbiddenStatus() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleAccessDenied(
                new org.springframework.security.access.AccessDeniedException("Access denied")
        );

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Bạn không có quyền truy cập tài nguyên này", response.getBody().getMessage());
    }

    @Test
    void handleDuplicateActiveConsultation_returnsConflictWithDto() {
        ResponseEntity<ApiResponse<com.medicare.backend.features.booking.dto.response.ActiveConsultationDto>> response =
                handler.handleDuplicateActiveConsultation(
                        new DuplicateActiveConsultationException("internal booking id=99; stack trace should not escape", 99L, com.medicare.backend.features.booking.enums.BookingStatus.APPROVED)
                );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Bạn đã có một yêu cầu hoặc phiên tư vấn trực tuyến đang hoạt động với bác sĩ này.", response.getBody().getMessage());
        assertNotNull(response.getBody().getData());
        assertEquals("DUPLICATE_CONSULTATION", response.getBody().getData().getCode());
        assertEquals(99L, response.getBody().getData().getExistingBookingId());
        assertEquals("APPROVED", response.getBody().getData().getStatus());
    }
}
