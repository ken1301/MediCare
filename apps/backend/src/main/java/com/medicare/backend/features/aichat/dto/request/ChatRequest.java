package com.medicare.backend.features.aichat.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {
    @NotBlank(message = "Nội dung chat không được để trống")
    @Size(max = 4000, message = "Nội dung chat không được vượt quá 4000 ký tự")
    private String message;
    private Long conversationId;

    @NotNull(message = "Chưa nhận được xác nhận đồng ý xử lý dữ liệu y tế")
    @AssertTrue(message = "Bạn phải đồng ý cho phép xử lý dữ liệu y tế bằng AI")
    private Boolean consentGiven;
}
