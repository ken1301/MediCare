package com.medicare.backend.features.chat.controller;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.chat.dto.request.SendMessageRequest;
import com.medicare.backend.features.chat.dto.response.ChatMessageResponse;
import com.medicare.backend.features.chat.service.ChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Slf4j
@Controller
@RequiredArgsConstructor
public class FamilyChatStompController {

    private final SimpMessagingTemplate messagingTemplate;
    private final ChatService chatService;
    private final UserRepository userRepository;

    @MessageMapping("/chat.sendMessage")
    public void sendFamilyMessage(@Payload @Valid SendMessageRequest request,
                                  Principal principal) {

        log.info("[FamilyChat] STOMP call to /app/chat.sendMessage initiated.");

        if (principal == null) {
            log.warn("[FamilyChat] Refused message from unauthenticated connection (principal is null).");
            return;
        }

        User user = null;
        if (principal instanceof UsernamePasswordAuthenticationToken) {
            Object principalObj = ((UsernamePasswordAuthenticationToken) principal).getPrincipal();
            if (principalObj instanceof User) {
                user = (User) principalObj;
                log.debug("[FamilyChat] Authentication principal resolved as application user.");
            } else if (principalObj instanceof org.springframework.security.core.userdetails.UserDetails) {
                String email = ((org.springframework.security.core.userdetails.UserDetails) principalObj).getUsername();
                log.debug("[FamilyChat] Authentication principal requires user lookup.");
                user = userRepository.findByEmail(email).orElse(null);
            }
        }

        if (user == null) {
            String email = principal.getName();
            log.debug("[FamilyChat] Falling back to authenticated principal lookup.");
            user = userRepository.findByEmail(email).orElse(null);
        }

        if (user == null) {
            log.warn("[FamilyChat] Refused message: unable to resolve authenticated User entity.");
            return;
        }

        Long familyId = request.getFamilyId();
        String content = request.getContent();
        log.info("[FamilyChat] Authenticated family message request");

        try {
            // chatService.saveMessage inherently performs family membership validation
            ChatMessageResponse saved = chatService.saveMessage(familyId, user.getId(), content);

            // Broadcast message to the family topic
            String destination = "/topic/family/" + familyId;
            messagingTemplate.convertAndSend(destination, saved);
            log.info("[FamilyChat] Broadcasted family message successfully");
        } catch (Exception e) {
            log.error("[FamilyChat] Error processing/broadcasting family message (exception={})", e.getClass().getSimpleName());
        }
    }
}
