package com.medicare.backend.features.booking.controller;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationSocketErrorResponse;
import com.medicare.backend.features.booking.service.ConsultationMessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Slf4j
@Controller
@RequiredArgsConstructor
public class ConsultationStompController {

    private static final String ERROR_DESTINATION = "/queue/consultation-errors";

    private final SimpMessagingTemplate messagingTemplate;
    private final ConsultationMessageService consultationMessageService;

    @MessageMapping("/consultation/thread/{threadId}")
    public void sendConsultationMessage(@DestinationVariable("threadId") Long threadId,
                                        @Payload @Valid SendConsultationMessageRequest request,
                                        java.security.Principal principal) {
        
        if (principal == null) {
            log.warn("[ConsultationChat] Refused message from unauthenticated user.");
            return;
        }

        if (principal instanceof Authentication authentication) {
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        try {
            ConsultationMessageResponse saved = consultationMessageService.sendMessage(threadId, request);
            messagingTemplate.convertAndSend("/topic/consultation/thread/" + threadId, saved);
            log.info("[ConsultationChat] Broadcast successful: thread={}, sender={}", threadId, principal.getName());
        } catch (AccessDeniedException e) {
            log.warn("[ConsultationChat] Rejected message for thread={}, sender={}: {}",
                    threadId, principal.getName(), e.getMessage());
            sendError(principal, threadId, "CONSULTATION_ACCESS_DENIED",
                    "Bạn không có quyền tham gia hoặc gửi tin nhắn trong phiên tư vấn này.", false);
        } catch (ResourceNotFoundException e) {
            log.warn("[ConsultationChat] Thread unavailable for thread={}, sender={}: {}",
                    threadId, principal.getName(), e.getMessage());
            sendError(principal, threadId, "CONSULTATION_THREAD_NOT_FOUND",
                    "Phiên tư vấn không tồn tại hoặc đã kết thúc.", false);
        } catch (BadRequestException e) {
            log.warn("[ConsultationChat] Message rejected for thread={}, sender={}: {}",
                    threadId, principal.getName(), e.getMessage());
            sendError(principal, threadId, "CONSULTATION_MESSAGE_REJECTED",
                    "Không thể gửi tin nhắn trong phiên tư vấn hiện tại.", false);
        } catch (Exception e) {
            log.error("[ConsultationChat] Failed to send message for thread={}, sender={}. Error: {}", threadId, principal.getName(), e.getMessage());
            sendError(principal, threadId, "CONSULTATION_INTERNAL_ERROR",
                    "Không thể gửi tin nhắn do lỗi hệ thống. Vui lòng thử lại sau.", true);
        }
    }

    private void sendError(Principal principal, Long threadId, String code, String message, boolean retryable) {
        messagingTemplate.convertAndSendToUser(
                principal.getName(),
                ERROR_DESTINATION,
                new ConsultationSocketErrorResponse(threadId, code, message, retryable)
        );
    }
}
