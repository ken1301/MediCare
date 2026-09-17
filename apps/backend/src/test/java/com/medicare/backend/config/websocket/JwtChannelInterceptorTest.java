package com.medicare.backend.config.websocket;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtChannelInterceptorTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private UserDetailsService userDetailsService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserGroupMembershipRepository userGroupMembershipRepository;

    @Mock
    private FamilyMemberRepository familyMemberRepository;

    @Mock
    private ConsultationThreadRepository consultationThreadRepository;

    @Mock
    private MessageChannel channel;

    @Test
    void preSend_rejectsConnectForDisabledUserWithStillValidToken() {
        JwtChannelInterceptor interceptor = new JwtChannelInterceptor(
                jwtService,
                userDetailsService,
                userRepository,
                userGroupMembershipRepository,
                familyMemberRepository,
                consultationThreadRepository
        );
        User disabledUser = User.builder()
                .email("locked@example.com")
                .passwordHash("hashed")
                .fullName("Locked User")
                .isActive(false)
                .build();
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer valid-token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(jwtService.extractUsername("valid-token")).thenReturn("locked@example.com");
        when(userDetailsService.loadUserByUsername("locked@example.com")).thenReturn(disabledUser);
        when(jwtService.isAccessTokenValid("valid-token", disabledUser)).thenReturn(true);

        assertThatThrownBy(() -> interceptor.preSend(message, channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Account disabled or locked");
    }

    @Test
    void preSend_rejectsUnknownSubscriptionDestination() {
        JwtChannelInterceptor interceptor = interceptor();
        Message<byte[]> message = subscribeMessage("/topic/unknown", authenticatedUser());

        assertThatThrownBy(() -> interceptor.preSend(message, channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Forbidden WebSocket subscription destination");
    }

    @Test
    void preSend_allowsAuthenticatedUserDestination() {
        JwtChannelInterceptor interceptor = interceptor();
        Message<byte[]> message = subscribeMessage("/user/queue/notifications", authenticatedUser());

        interceptor.preSend(message, channel);
    }

    @Test
    void preSend_rejectsBlankSubscriptionDestination() {
        JwtChannelInterceptor interceptor = interceptor();
        Message<byte[]> message = subscribeMessage("", authenticatedUser());

        assertThatThrownBy(() -> interceptor.preSend(message, channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Invalid WebSocket subscription destination");
    }

    @Test
    void preSend_rejectsSubscribeForDisabledUserWithAuthenticatedPrincipal() {
        JwtChannelInterceptor interceptor = interceptor();
        User disabledUser = User.builder()
                .email("disabled@example.com")
                .passwordHash("hashed")
                .fullName("Disabled User")
                .isActive(false)
                .build();
        disabledUser.setId(10L);
        Message<byte[]> message = subscribeMessage("/user/queue/notifications", disabledUser);

        assertThatThrownBy(() -> interceptor.preSend(message, channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthorized WebSocket subscription");
    }

    private JwtChannelInterceptor interceptor() {
        return new JwtChannelInterceptor(
                jwtService,
                userDetailsService,
                userRepository,
                userGroupMembershipRepository,
                familyMemberRepository,
                consultationThreadRepository
        );
    }

    private User authenticatedUser() {
        User user = User.builder()
                .email("member@example.com")
                .passwordHash("hashed")
                .fullName("Member")
                .build();
        user.setId(7L);
        return user;
    }

    private Message<byte[]> subscribeMessage(String destination, User user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        accessor.setUser(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
