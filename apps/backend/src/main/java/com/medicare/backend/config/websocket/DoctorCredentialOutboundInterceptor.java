package com.medicare.backend.config.websocket;

import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import java.security.Principal;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Rechecks consultation eligibility for every broker-to-client delivery.
 * The simple broker does not expose a safe subscription-revocation hook here,
 * so an old subscription may remain allocated until disconnect; its payloads
 * are nevertheless suppressed as soon as eligibility is lost.
 */
@Component
@RequiredArgsConstructor
public class DoctorCredentialOutboundInterceptor implements ChannelInterceptor {

    private static final String CONSULTATION_TOPIC_PREFIX = "/topic/consultation/thread/";

    private final ConsultationThreadRepository consultationThreadRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final UserRepository userRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final ObjectProvider<SimpUserRegistry> simpUserRegistryProvider;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        String destination = SimpMessageHeaderAccessor.wrap(message).getDestination();
        if (destination == null || !destination.startsWith(CONSULTATION_TOPIC_PREFIX)) {
            return message;
        }

        Long threadId = parseThreadId(destination);
        if (threadId == null) {
            return null;
        }
        ConsultationThread thread = consultationThreadRepository.findAccessContextById(threadId).orElse(null);
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(message);
        String recipientEmail = resolveRecipientEmail(accessor);
        User recipient = recipientEmail == null
                ? null
                : userRepository.findByEmail(recipientEmail).orElse(null);
        if (thread == null || recipient == null || !isAccountAllowed(recipient)) {
            return null;
        }

        if (recipient.getRole() == Role.DOCTOR) {
            if (!thread.getDoctor().getId().equals(recipient.getId())
                    || !doctorCredentialPolicy.isEligibleDoctor(thread.getDoctor())) {
                return null;
            }
        } else if (thread.getPatient().getId().equals(recipient.getId())) {
            if (thread.getHealthProfile() == null || thread.getHealthProfile().getDeletedAt() != null) {
                return null;
            }
            try {
                familySecurityUtil.checkCanReadHealthProfile(thread.getHealthProfile(), recipient);
            } catch (AccessDeniedException denied) {
                return null;
            }
            if (!doctorCredentialPolicy.isEligibleDoctor(thread.getDoctor())) {
                return null;
            }
        } else {
            return null;
        }
        return message;
    }

    private String resolveRecipientEmail(SimpMessageHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal != null) {
            return principal.getName();
        }

        // SimpleBrokerMessageHandler fans a topic message out with the target
        // session id, but does not copy the subscriber principal to the frame.
        // Resolve the target session through the broker's user registry so the
        // per-recipient family and credential checks still run.
        String sessionId = accessor.getSessionId();
        if (sessionId == null) {
            return null;
        }
        SimpUserRegistry simpUserRegistry = simpUserRegistryProvider.getIfAvailable();
        if (simpUserRegistry == null) {
            return null;
        }
        return simpUserRegistry.getUsers().stream()
                .map(user -> user.getSession(sessionId))
                .filter(Objects::nonNull)
                .map(SimpSession::getUser)
                .filter(Objects::nonNull)
                .map(SimpUser::getName)
                .findFirst()
                .orElse(null);
    }

    private boolean isAccountAllowed(User user) {
        return user.isEnabled()
                && user.isAccountNonLocked()
                && user.isAccountNonExpired()
                && user.isCredentialsNonExpired();
    }

    private Long parseThreadId(String destination) {
        String value = destination.substring(CONSULTATION_TOPIC_PREFIX.length());
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
