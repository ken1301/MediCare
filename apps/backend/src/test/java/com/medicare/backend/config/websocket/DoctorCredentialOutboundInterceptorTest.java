package com.medicare.backend.config.websocket;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class DoctorCredentialOutboundInterceptorTest {

    @Mock private ConsultationThreadRepository consultationThreadRepository;
    @Mock private DoctorCredentialPolicy doctorCredentialPolicy;
    @Mock private UserRepository userRepository;
    @Mock private FamilySecurityUtil familySecurityUtil;
    @Mock private SimpUserRegistry simpUserRegistry;
    @Mock private ObjectProvider<SimpUserRegistry> simpUserRegistryProvider;
    @Mock private SimpUser simpUser;
    @Mock private SimpSession simpSession;
    @Mock private MessageChannel channel;

    @Test
    void suppressesClinicalDeliveryToAlreadyOpenSubscriptionWhenDoctorIsIneligible() {
        User patient = user(1L, "patient@example.com", Role.USER);
        User doctor = user(2L, "doctor@example.com", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder().patient(patient).doctor(doctor).build();
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        Message<byte[]> message = outboundMessage("/topic/consultation/thread/42", doctor);

        assertNull(interceptor().preSend(message, channel));
    }

    @Test
    void allowsClinicalDeliveryWhileDoctorRemainsEligible() {
        User patient = user(1L, "patient@example.com", Role.USER);
        User doctor = user(2L, "doctor@example.com", Role.DOCTOR);
        ConsultationThread thread = ConsultationThread.builder().patient(patient).doctor(doctor).build();
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(true);

        Message<byte[]> message = outboundMessage("/topic/consultation/thread/42", doctor);

        assertSame(message, interceptor().preSend(message, channel));
    }

    @Test
    void suppressesDeliveryToPatientAfterAccountIsDisabledOrDeleted() {
        User patientPrincipal = user(1L, "patient@example.com", Role.USER);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patientPrincipal)
                .doctor(user(2L, "doctor@example.com", Role.DOCTOR))
                .build();
        User disabledPatient = user(1L, patientPrincipal.getEmail(), Role.USER);
        disabledPatient.setIsActive(false);
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail(patientPrincipal.getEmail())).thenReturn(Optional.of(disabledPatient));

        assertNull(interceptor().preSend(
                outboundMessage("/topic/consultation/thread/42", patientPrincipal), channel));
    }

    @Test
    void suppressesDeliveryAfterFamilyProfileAccessIsRevoked() {
        User patient = user(1L, "patient@example.com", Role.USER);
        var family = com.medicare.backend.features.family.entity.Family.builder().build();
        family.setId(55L);
        var profile = com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                .family(family)
                .fullName("Dependent")
                .build();
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(user(2L, "doctor@example.com", Role.DOCTOR))
                .healthProfile(profile)
                .build();
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        doThrow(new org.springframework.security.access.AccessDeniedException("membership revoked"))
                .when(familySecurityUtil).checkCanReadHealthProfile(profile, patient);

        assertNull(interceptor().preSend(outboundMessage("/topic/consultation/thread/42", patient), channel));
    }

    @Test
    void suppressesPatientDeliveryWhenConsultationThreadHasNoHealthProfile() {
        User patient = user(1L, "patient@example.com", Role.USER);
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(user(2L, "doctor@example.com", Role.DOCTOR))
                .build();
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));

        assertNull(interceptor().preSend(outboundMessage(
                "/topic/consultation/thread/42", patient), channel));
    }

    @Test
    void simpleBrokerFanoutResolvesRecipientFromSessionWhenPrincipalIsAbsent() {
        User patient = user(1L, "patient@example.com", Role.USER);
        User doctor = user(2L, "doctor@example.com", Role.DOCTOR);
        var profile = com.medicare.backend.features.healthprofile.entity.HealthProfile.builder()
                .user(patient)
                .fullName("Patient")
                .build();
        ConsultationThread thread = ConsultationThread.builder()
                .patient(patient)
                .doctor(doctor)
                .healthProfile(profile)
                .build();
        when(consultationThreadRepository.findAccessContextById(42L)).thenReturn(Optional.of(thread));
        when(simpUserRegistry.getUsers()).thenReturn(Set.of(simpUser));
        when(simpUserRegistryProvider.getIfAvailable()).thenReturn(simpUserRegistry);
        when(simpUser.getSession("patient-session")).thenReturn(simpSession);
        when(simpSession.getUser()).thenReturn(simpUser);
        when(simpUser.getName()).thenReturn(patient.getEmail());
        when(userRepository.findByEmail(patient.getEmail())).thenReturn(Optional.of(patient));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(true);

        ExecutorSubscribableChannel clientInbound = new ExecutorSubscribableChannel(new SyncTaskExecutor());
        ExecutorSubscribableChannel clientOutbound = new ExecutorSubscribableChannel(new SyncTaskExecutor());
        ExecutorSubscribableChannel brokerChannel = new ExecutorSubscribableChannel(new SyncTaskExecutor());
        clientOutbound.addInterceptor(interceptor());
        var delivered = new ArrayList<Message<?>>();
        clientOutbound.subscribe(message -> {
            if (SimpMessageHeaderAccessor.wrap(message).getMessageType() == SimpMessageType.MESSAGE) {
                delivered.add(message);
            }
        });

        SimpleBrokerMessageHandler broker = new SimpleBrokerMessageHandler(
                clientInbound, clientOutbound, brokerChannel, Set.of("/topic"));
        broker.start();
        try {
            SimpMessageHeaderAccessor connect = SimpMessageHeaderAccessor.create(SimpMessageType.CONNECT);
            connect.setSessionId("patient-session");
            connect.setUser(new UsernamePasswordAuthenticationToken(
                    patient, null, patient.getAuthorities()));
            connect.setLeaveMutable(true);
            clientInbound.send(MessageBuilder.createMessage(new byte[0], connect.getMessageHeaders()));
            clientInbound.send(brokerMessage(
                    SimpMessageType.SUBSCRIBE,
                    "/topic/consultation/thread/42",
                    "patient-session",
                    "subscription-1"));
            brokerChannel.send(brokerMessage(
                    SimpMessageType.MESSAGE,
                    "/topic/consultation/thread/42",
                    null,
                    null));
        } finally {
            broker.stop();
        }

        org.junit.jupiter.api.Assertions.assertEquals(1, delivered.size());
        org.junit.jupiter.api.Assertions.assertNull(
                SimpMessageHeaderAccessor.wrap(delivered.get(0)).getUser(),
                "Simple broker fanout does not attach the subscriber principal");
    }

    private DoctorCredentialOutboundInterceptor interceptor() {
        return new DoctorCredentialOutboundInterceptor(
                consultationThreadRepository, doctorCredentialPolicy, userRepository, familySecurityUtil,
                simpUserRegistryProvider);
    }

    private User user(Long id, String email, Role role) {
        User user = User.builder().email(email).role(role).isActive(true).build();
        user.setId(id);
        return user;
    }

    private Message<byte[]> outboundMessage(String destination, User recipient) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();
        accessor.setDestination(destination);
        accessor.setUser(new UsernamePasswordAuthenticationToken(
                recipient, null, recipient.getAuthorities()));
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Message<byte[]> brokerMessage(
            SimpMessageType type, String destination, String sessionId, String subscriptionId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(type);
        accessor.setDestination(destination);
        accessor.setSessionId(sessionId);
        accessor.setSubscriptionId(subscriptionId);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
