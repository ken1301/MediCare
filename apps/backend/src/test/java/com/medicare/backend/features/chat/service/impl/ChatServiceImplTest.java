package com.medicare.backend.features.chat.service.impl;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.chat.entity.ChatMessage;
import com.medicare.backend.features.chat.entity.GroupChatMessage;
import com.medicare.backend.features.chat.repository.ChatMessageRepository;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;
    @Mock
    private GroupChatMessageRepository groupChatMessageRepository;
    @Mock
    private FamilyRepository familyRepository;
    @Mock
    private FamilyMemberRepository familyMemberRepository;
    @Mock
    private ChatGroupRepository chatGroupRepository;
    @Mock
    private UserGroupMembershipRepository userGroupMembershipRepository;
    @Mock
    private ReportTicketRepository reportTicketRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ChatServiceImpl chatService;

    @Test
    void saveMessage_notifiesOtherFamilyMembers() {
        User sender = user(1L, "sender@example.com", "Sender");
        User recipient = user(2L, "recipient@example.com", "Recipient");
        Family family = Family.builder().name("MediCare Home").owner(sender).build();
        family.setId(100L);

        when(familyRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(family));
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
        when(familyMemberRepository.existsByFamilyIdAndUserId(100L, 1L)).thenReturn(true);
        when(chatMessageRepository.save(org.mockito.ArgumentMatchers.any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(500L);
            return message;
        });
        when(familyMemberRepository.findAllByFamilyIdWithUser(100L)).thenReturn(List.of(
                FamilyMember.builder().family(family).user(sender).build(),
                FamilyMember.builder().family(family).user(recipient).build()
        ));

        chatService.saveMessage(100L, 1L, "Xin chào MediCare");
        verify(familyMemberRepository).findAllByFamilyIdWithUser(100L);
        verify(familyMemberRepository, never()).findAllByFamilyId(100L);

        verify(notificationService).createNotificationForUsers(
                argThat(users -> users.size() == 1 && users.get(0).getId().equals(2L)),
                eq("Tin nhắn gia đình mới"),
                contains("Sender: Xin chào MediCare"),
                eq(NotificationType.CHAT),
                eq("FAMILY_CHAT"),
                eq(100L)
        );
    }

    @Test
    void saveGroupMessage_rejectsFrozenGroup() {
        User sender = user(1L, "sender@example.com", "Sender");
        ChatGroup group = ChatGroup.builder()
                .name("Pediatrics")
                .isFrozen(true)
                .build();
        group.setId(22L);

        when(chatGroupRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(group));
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
        when(userGroupMembershipRepository.existsByGroupIdAndUserId(22L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> chatService.saveGroupMessage(22L, 1L, "Xin chao"))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class);
    }

    @Test
    void saveGroupMessage_notifiesOtherGroupMembers() {
        User sender = user(1L, "sender@example.com", "Sender");
        User recipient = user(2L, "recipient@example.com", "Recipient");
        ChatGroup group = ChatGroup.builder()
                .name("Pediatrics")
                .isFrozen(false)
                .build();
        group.setId(22L);

        when(chatGroupRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(group));
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
        when(userGroupMembershipRepository.existsByGroupIdAndUserId(22L, 1L)).thenReturn(true);
        when(groupChatMessageRepository.save(org.mockito.ArgumentMatchers.any(GroupChatMessage.class))).thenAnswer(invocation -> {
            GroupChatMessage message = invocation.getArgument(0);
            message.setId(600L);
            return message;
        });

        UserGroupMembership m1 = mock(UserGroupMembership.class);
        UserGroupMembership m2 = mock(UserGroupMembership.class);
        when(m1.getUser()).thenReturn(sender);
        when(m2.getUser()).thenReturn(recipient);
        when(userGroupMembershipRepository.findAllByGroupIdWithUserOrderByGroupRoleDescJoinedAtAsc(22L))
                .thenReturn(List.of(m1, m2));

        chatService.saveGroupMessage(22L, 1L, "Xin chào nhóm");

        verify(chatGroupRepository).findByIdForUpdate(22L);

        verify(notificationService).createNotificationForUsers(
                argThat(users -> users.size() == 1 && users.get(0).getId().equals(2L)),
                eq("Tin nhắn nhóm mới"),
                contains("Sender: Xin chào nhóm"),
                eq(NotificationType.CHAT),
                eq("GROUP_CHAT"),
                eq(22L)
        );
    }

    @Test
    void reportGroupMessage_persistsOnlyTheChatMessageTarget() {
        User reporter = user(1L, "reporter@example.com", "Reporter");
        ChatGroup group = ChatGroup.builder().name("Pediatrics").isFrozen(false).build();
        group.setId(22L);
        GroupChatMessage message = GroupChatMessage.builder()
                .group(group)
                .sender(user(2L, "sender@example.com", "Sender"))
                .content("Nội dung cần kiểm duyệt")
                .build();
        message.setId(600L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(reporter));
        when(groupChatMessageRepository.findByIdForUpdate(600L)).thenReturn(Optional.of(message));
        when(userGroupMembershipRepository.existsByGroupIdAndUserId(22L, 1L)).thenReturn(true);

        chatService.reportGroupMessage(600L, 1L, "Nội dung không phù hợp");

        verify(reportTicketRepository).save(argThat(report ->
                report.getReportedPost() == null
                        && report.getReportedChatMessage() == message
                        && report.getReporter() == reporter
                        && report.getReason().equals("Nội dung không phù hợp")));
    }

    @Test
    void reportGroupMessage_rejectsDuplicatePendingReport() {
        User reporter = user(1L, "reporter@example.com", "Reporter");
        ChatGroup group = ChatGroup.builder().name("Pediatrics").isFrozen(false).build();
        group.setId(22L);
        GroupChatMessage message = GroupChatMessage.builder()
                .group(group)
                .sender(user(2L, "sender@example.com", "Sender"))
                .content("Nội dung cần kiểm duyệt")
                .build();
        message.setId(600L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(reporter));
        when(groupChatMessageRepository.findByIdForUpdate(600L)).thenReturn(Optional.of(message));
        when(userGroupMembershipRepository.existsByGroupIdAndUserId(22L, 1L)).thenReturn(true);
        when(reportTicketRepository.existsByReporterIdAndReportedChatMessageIdAndStatus(
                1L, 600L, com.medicare.backend.features.community.enums.ReportStatus.PENDING))
                .thenReturn(true);

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        chatService.reportGroupMessage(600L, 1L, "Nội dung không phù hợp"))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class);
        verify(reportTicketRepository, org.mockito.Mockito.never())
                .save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void saveMessage_rejectsOversizedContentAtServiceBoundary() {
        User sender = user(1L, "sender@example.com", "Sender");
        Family family = Family.builder().name("MediCare Home").owner(sender).build();
        family.setId(100L);

        when(familyRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(family));
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
        when(familyMemberRepository.existsByFamilyIdAndUserId(100L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> chatService.saveMessage(100L, 1L, "m".repeat(2001)))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Nội dung tin nhắn không được vượt quá 2000 ký tự");
        verify(chatMessageRepository, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void saveGroupMessage_rejectsOversizedContentAtServiceBoundary() {
        User sender = user(1L, "sender@example.com", "Sender");
        ChatGroup group = ChatGroup.builder()
                .name("Pediatrics")
                .isFrozen(false)
                .build();
        group.setId(22L);

        when(chatGroupRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(group));
        when(userRepository.findById(1L)).thenReturn(Optional.of(sender));
        when(userGroupMembershipRepository.existsByGroupIdAndUserId(22L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> chatService.saveGroupMessage(22L, 1L, "m".repeat(2001)))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Nội dung tin nhắn không được vượt quá 2000 ký tự");
        verify(groupChatMessageRepository, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void saveMessage_rejectsInvalidIdentifiersBeforeLookup() {
        assertThatThrownBy(() -> chatService.saveMessage(0L, 1L, "Xin chao"))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Mã gia đình không hợp lệ");
        org.mockito.Mockito.verifyNoInteractions(familyRepository, userRepository);
    }

    @Test
    void getFamilyMessages_rejectsInvalidRequesterBeforeMembershipLookup() {
        assertThatThrownBy(() -> chatService.getFamilyMessages(100L, 0L, null))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Mã người yêu cầu không hợp lệ");
        org.mockito.Mockito.verifyNoInteractions(familyMemberRepository, chatMessageRepository);
    }

    @Test
    void getGroupMessages_rejectsInvalidGroupBeforeUserLookup() {
        assertThatThrownBy(() -> chatService.getGroupMessages(0L, 1L, null))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Mã nhóm không hợp lệ");
        org.mockito.Mockito.verifyNoInteractions(userRepository, chatGroupRepository);
    }

    @Test
    void reportGroupMessage_rejectsInvalidMessageBeforeUserLookup() {
        assertThatThrownBy(() -> chatService.reportGroupMessage(0L, 1L, "Lý do"))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class)
                .hasMessage("Mã tin nhắn không hợp lệ");
        org.mockito.Mockito.verifyNoInteractions(userRepository, groupChatMessageRepository);
    }

    private static User user(Long id, String email, String fullName) {
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .role(Role.USER)
                .build();
        user.setId(id);
        return user;
    }
}
