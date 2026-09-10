package com.medicare.backend.features.booking.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;
import com.medicare.backend.features.booking.service.ConsultationMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;

import java.util.List;

@RestController
@RequestMapping("/consultations")
@RequiredArgsConstructor
public class ConsultationMessageController {

    private final ConsultationMessageService consultationMessageService;

    @GetMapping("/threads/{threadId}/messages")
    public ResponseEntity<ApiResponse<List<ConsultationMessageResponse>>> getMessages(@PathVariable("threadId") Long threadId) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách tin nhắn thành công", consultationMessageService.getMessages(threadId)));
    }

    @GetMapping("/threads/{threadId}/messages/v2")
    public ResponseEntity<ApiResponse<PageResponse<ConsultationMessageResponse>>> getMessagesPage(
            @PathVariable("threadId") Long threadId,
            @PageableDefault(size = 50, sort = {"createdAt", "id"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách tin nhắn thành công",
                consultationMessageService.getMessagesPage(threadId, pageable)));
    }
}
