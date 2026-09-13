package com.medicare.backend.features.chat.controller;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.chat.dto.request.SendGroupMessageRequest;
import com.medicare.backend.features.chat.dto.request.SendMessageRequest;
import com.medicare.backend.features.chat.service.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.security.Principal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatStompControllerFailureTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private ChatService chatService;

    @Mock
    private UserRepository userRepository;

    private GroupChatStompController groupController;
    private FamilyChatStompController familyController;

    @BeforeEach
    void setUp() {
        groupController = new GroupChatStompController(messagingTemplate, chatService, userRepository);
        familyController = new FamilyChatStompController(messagingTemplate, chatService, userRepository);
    }

    @Test
    void groupMessage_rejectsMissingPrincipalBeforeServiceCall() {
        SendGroupMessageRequest request = new SendGroupMessageRequest();
        request.setContent("hello");

        assertThrows(AccessDeniedException.class,
                () -> groupController.sendGroupMessage(42L, request, null));

        verify(chatService, never()).saveGroupMessage(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void familyMessage_rejectsMissingPrincipalBeforeServiceCall() {
        SendMessageRequest request = new SendMessageRequest();
        request.setFamilyId(42L);
        request.setContent("hello");

        assertThrows(AccessDeniedException.class,
                () -> familyController.sendFamilyMessage(request, null));

        verify(chatService, never()).saveMessage(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void groupMessage_convertsUnexpectedFailureToGenericMessagingException() {
        User user = user(7L);
        Principal principal = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SendGroupMessageRequest request = new SendGroupMessageRequest();
        request.setContent("hello");
        when(chatService.saveGroupMessage(42L, 7L, "hello"))
                .thenThrow(new IllegalStateException("database secret"));

        MessagingException exception = assertThrows(MessagingException.class,
                () -> groupController.sendGroupMessage(42L, request, principal));

        org.junit.jupiter.api.Assertions.assertEquals("Unable to process group chat message.", exception.getMessage());
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void familyMessage_convertsUnexpectedFailureToGenericMessagingException() {
        User user = user(7L);
        Principal principal = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SendMessageRequest request = new SendMessageRequest();
        request.setFamilyId(42L);
        request.setContent("hello");
        when(chatService.saveMessage(42L, 7L, "hello"))
                .thenThrow(new IllegalStateException("database secret"));

        MessagingException exception = assertThrows(MessagingException.class,
                () -> familyController.sendFamilyMessage(request, principal));

        org.junit.jupiter.api.Assertions.assertEquals("Unable to process family chat message.", exception.getMessage());
        verifyNoInteractions(messagingTemplate);
    }

    private static User user(long id) {
        User user = User.builder()
                .email("chat-user@example.com")
                .fullName("Chat User")
                .build();
        user.setId(id);
        return user;
    }
}
