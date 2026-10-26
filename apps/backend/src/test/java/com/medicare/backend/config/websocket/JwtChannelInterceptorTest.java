package com.medicare.backend.config.websocket;

import com.medicare.backend.config.security.JwtService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.security.Principal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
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
    private DoctorCredentialPolicy doctorCredentialPolicy;

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private MessageChannel channel;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void preSend_allowsSendWhenCurrentPersistedAccountIsActive() {
        JwtChannelInterceptor interceptor = interceptor();
        User connectedUser = user(7L, "patient@example.com", Role.USER);
        Principal principal = connect(interceptor, "valid-patient-token", connectedUser);
        when(userRepository.findByEmail(connectedUser.getEmail())).thenReturn(Optional.of(connectedUser));
        Message<byte[]> message = sendMessage("/app/consultation/thread/99", principal);

        assertThat(interceptor.preSend(message, channel)).isSameAs(message);

        verify(userRepository).findByEmail(connectedUser.getEmail());
    }

    @Test
    void preSend_rejectsSendWhenAccountWasDisabledAfterConnect() {
        JwtChannelInterceptor interceptor = interceptor();
        User connectedPatient = user(7L, "patient@example.com", Role.USER);
        User connectedDoctor = user(8L, "doctor@example.com", Role.DOCTOR);
        Principal patientPrincipal = connect(interceptor, "valid-patient-token", connectedPatient);
        Principal doctorPrincipal = connect(interceptor, "valid-doctor-token", connectedDoctor);
        User disabledPatient = user(7L, "patient@example.com", Role.USER);
        disabledPatient.setIsActive(false);
        User disabledDoctor = user(8L, "doctor@example.com", Role.DOCTOR);
        disabledDoctor.setIsActive(false);
        when(userRepository.findByEmail(disabledPatient.getEmail())).thenReturn(Optional.of(disabledPatient));
        when(userRepository.findByEmail(disabledDoctor.getEmail())).thenReturn(Optional.of(disabledDoctor));

        assertThatThrownBy(() -> interceptor.preSend(
                sendMessage("/app/consultation/thread/99", patientPrincipal), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthorized WebSocket send");
        assertThatThrownBy(() -> interceptor.preSend(
                sendMessage("/app/consultation/thread/99", doctorPrincipal), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthorized WebSocket send");

        verify(userRepository).findByEmail(disabledPatient.getEmail());
        verify(userRepository).findByEmail(disabledDoctor.getEmail());
    }

    @Test
    void preSend_rejectsSendWhenConnectedAccountNoLongerExists() {
        JwtChannelInterceptor interceptor = interceptor();
        User connectedUser = user(7L, "patient@example.com", Role.USER);
        Principal principal = connect(interceptor, "valid-patient-token", connectedUser);
        when(userRepository.findByEmail(connectedUser.getEmail())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preSend(
                sendMessage("/app/consultation/thread/99", principal), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthorized WebSocket send");

        verify(userRepository).findByEmail(connectedUser.getEmail());
    }

    @Test
    void preSend_rejectsConnectForDisabledUserWithStillValidToken() {
        JwtChannelInterceptor interceptor = new JwtChannelInterceptor(
                jwtService,
                userDetailsService,
                userRepository,
                userGroupMembershipRepository,
                familyMemberRepository,
                consultationThreadRepository,
                doctorCredentialPolicy,
                familySecurityUtil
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
        User user = authenticatedUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        Message<byte[]> message = subscribeMessage("/topic/unknown", user);

        assertThatThrownBy(() -> interceptor.preSend(message, channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Forbidden WebSocket subscription destination");
    }

    @Test
    void preSend_allowsAuthenticatedUserDestination() {
        JwtChannelInterceptor interceptor = interceptor();
        User user = authenticatedUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        Message<byte[]> message = subscribeMessage("/user/queue/notifications", user);

        interceptor.preSend(message, channel);
    }

    @Test
    void preSend_allowsConsultationParticipantsAndRejectsNonParticipantAdmin() {
        JwtChannelInterceptor interceptor = interceptor();
        User patient = user(7L, "patient@example.com", Role.USER);
        User doctor = user(8L, "doctor@example.com", Role.DOCTOR);
        User admin = user(9L, "admin@example.com", Role.ADMIN);
        String destination = "/topic/consultation/thread/99";

        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));

        when(consultationThreadRepository.findAccessContextById(99L)).thenReturn(Optional.of(
                com.medicare.backend.features.booking.entity.ConsultationThread.builder()
                        .patient(patient)
                        .doctor(doctor)
                        .build()));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(true);

        interceptor.preSend(subscribeMessage(destination, patient), channel);
        interceptor.preSend(subscribeMessage(destination, doctor), channel);

        assertThatThrownBy(() -> interceptor.preSend(subscribeMessage(destination, admin), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Forbidden WebSocket consultation subscription");

        when(userGroupMembershipRepository.existsByGroupIdAndUserId(3L, 9L)).thenReturn(false);
        interceptor.preSend(subscribeMessage("/topic/group/3", admin), channel);

        verify(consultationThreadRepository, org.mockito.Mockito.times(3)).findAccessContextById(99L);
    }

    @Test
    void preSend_rejectsExistingDoctorSubscriptionAfterCredentialBecomesIneligible() {
        JwtChannelInterceptor interceptor = interceptor();
        User doctor = user(8L, "doctor@example.com", Role.DOCTOR);
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        var thread = com.medicare.backend.features.booking.entity.ConsultationThread.builder()
                .patient(user(7L, "patient@example.com", Role.USER))
                .doctor(doctor)
                .build();
        when(consultationThreadRepository.findAccessContextById(99L)).thenReturn(Optional.of(thread));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/topic/consultation/thread/99", doctor), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Forbidden WebSocket consultation subscription");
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

    @Test
    void preSend_rejectsSubscriptionWhenAccountWasDisabledAfterConnect() {
        JwtChannelInterceptor interceptor = interceptor();
        User connectedUser = user(10L, "disabled-after-connect@example.com", Role.USER);
        User disabledUser = user(10L, connectedUser.getEmail(), Role.USER);
        disabledUser.setIsActive(false);
        when(userRepository.findByEmail(connectedUser.getEmail())).thenReturn(Optional.of(disabledUser));

        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/user/queue/notifications", connectedUser), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthorized WebSocket subscription");
    }

    @Test
    void preSend_rejectsPatientSubscriptionAfterFamilyProfileAccessWasRevoked() {
        JwtChannelInterceptor interceptor = interceptor();
        User patient = user(7L, "patient@example.com", Role.USER);
        User doctor = user(8L, "doctor@example.com", Role.DOCTOR);
        var family = com.medicare.backend.features.family.entity.Family.builder().build();
        family.setId(55L);
        var profile = com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                .family(family)
                .fullName("Dependent")
                .build();
        var thread = com.medicare.backend.features.booking.entity.ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .build();
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(consultationThreadRepository.findAccessContextById(99L)).thenReturn(Optional.of(thread));
        org.mockito.Mockito.doThrow(new AccessDeniedException("family membership revoked"))
                .when(familySecurityUtil).checkCanReadHealthProfile(profile, patient);

        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/topic/consultation/thread/99", patient), channel))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("family membership revoked");
    }

    private JwtChannelInterceptor interceptor() {
        return new JwtChannelInterceptor(
                jwtService,
                userDetailsService,
                userRepository,
                userGroupMembershipRepository,
                familyMemberRepository,
                consultationThreadRepository,
                doctorCredentialPolicy,
                familySecurityUtil
        );
    }

    private Principal connect(
            JwtChannelInterceptor interceptor,
            String jwt,
            User userDetails
    ) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + jwt);
        accessor.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        when(jwtService.extractUsername(jwt)).thenReturn(userDetails.getEmail());
        when(userDetailsService.loadUserByUsername(userDetails.getEmail())).thenReturn(userDetails);
        when(jwtService.isAccessTokenValid(jwt, userDetails)).thenReturn(true);

        interceptor.preSend(message, channel);

        return StompHeaderAccessor.wrap(message).getUser();
    }

    private Message<byte[]> sendMessage(String destination, Principal principal) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setDestination(destination);
        accessor.setUser(principal);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private User authenticatedUser() {
        return user(7L, "member@example.com", Role.USER);
    }

    private User user(Long id, String email, Role role) {
        User user = User.builder()
                .email(email)
                .passwordHash("hashed")
                .fullName(role.name())
                .role(role)
                .build();
        user.setId(id);
        return user;
    }

    private Message<byte[]> subscribeMessage(String destination, User user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        accessor.setUser(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
