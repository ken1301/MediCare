package com.medicare.backend.features.aichat.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateAiChatConsentRequest {
    @NotBlank
    @Size(max = 80)
    private String noticeVersion;

    @AssertTrue(message = "Cần xác nhận đã đọc thông tin xử lý dữ liệu AI Chat")
    private Boolean acknowledged;
}
