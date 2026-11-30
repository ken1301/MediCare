package com.medicare.backend.features.chat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.chat.dto.request.SendGroupMessageRequest;
import com.medicare.backend.features.chat.dto.response.ChatMessageResponse;
import com.medicare.backend.features.chat.service.ChatService;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Slf4j
@RequestMapping("/communities")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class GroupChatController {

    private final ChatService chatService;
    private final SimpMessagingTemplate messagingTemplate;

    @GetMapping("/{groupId}/messages")
    public ApiResponse<PageResponse<ChatMessageResponse>> getGroupMessages(
            @PathVariable("groupId") Long groupId,
            @AuthenticationPrincipal User user,
            @PageableDefault(size = 30, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(PageResponse.of(chatService.getGroupMessages(groupId, user.getId(), pageable)));
    }

    @PostMapping("/{groupId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ChatMessageResponse> sendGroupMessage(
            @PathVariable("groupId") Long groupId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody SendGroupMessageRequest request) {
        ChatMessageResponse saved = chatService.saveGroupMessage(groupId, user.getId(), request.getContent());
        try {
            messagingTemplate.convertAndSend("/topic/group/" + groupId, saved);
        } catch (MessagingException ex) {
            // Persistence succeeded. Keep the HTTP acknowledgement valid.
            log.warn("Could not broadcast saved group message ({})", ex.getClass().getSimpleName());
        }
        return ApiResponse.success("Da gui tin nhan", saved);
    }

    @PostMapping("/messages/{messageId}/report")
    public ApiResponse<Void> reportGroupMessage(
            @PathVariable("messageId") Long messageId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ReportPostRequest request) {
        chatService.reportGroupMessage(messageId, user.getId(), request.getReason());
        return ApiResponse.success("Da gui bao cao tin nhan", null);
    }
}
