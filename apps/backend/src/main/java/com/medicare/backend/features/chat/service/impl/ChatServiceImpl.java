package com.medicare.backend.features.chat.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.chat.dto.response.ChatMessageResponse;
import com.medicare.backend.features.chat.entity.ChatMessage;
import com.medicare.backend.features.chat.entity.GroupChatMessage;
import com.medicare.backend.features.chat.repository.ChatMessageRepository;
import com.medicare.backend.features.chat.repository.GroupChatMessageRepository;
import com.medicare.backend.features.chat.service.ChatService;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.ReportTicket;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final GroupChatMessageRepository groupChatMessageRepository;
    private final FamilyRepository familyRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final ChatGroupRepository chatGroupRepository;
    private final UserGroupMembershipRepository userGroupMembershipRepository;
    private final ReportTicketRepository reportTicketRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    private static final int MAX_MESSAGE_LENGTH = 2000;

    @Override
    @Transactional
    public ChatMessageResponse saveMessage(Long familyId, Long senderId, String content) {
        requirePositiveId(familyId, "Mã gia đình không hợp lệ");
        requirePositiveId(senderId, "Mã người gửi không hợp lệ");
        Family family = familyRepository.findByIdForUpdate(familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Family", familyId));

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new ResourceNotFoundException("User", senderId));

        // Kiểm tra người gửi có thuộc gia đình này không
        boolean isMember = familyMemberRepository.existsByFamilyIdAndUserId(familyId, senderId);
        if (!isMember) {
            throw new BadRequestException("Bạn không phải thành viên của gia đình này.");
        }

        ChatMessage message = ChatMessage.builder()
                .family(family)
                .sender(sender)
                .content(normalizeContent(content))
                .build();

        ChatMessage saved = chatMessageRepository.save(message);
        notifyFamilyMessage(saved);
        log.info("[Chat] Lưu tin nhắn thành công");

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ChatMessageResponse saveGroupMessage(Long groupId, Long senderId, String content) {
        requirePositiveId(groupId, "Mã nhóm không hợp lệ");
        requirePositiveId(senderId, "Mã người gửi không hợp lệ");
        ChatGroup group = chatGroupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatGroup", groupId));
        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new ResourceNotFoundException("User", senderId));
        ensureCanEnterGroup(groupId, sender);
        if (group.isFrozen()) {
            throw new BadRequestException("Nhom dang tam khoa, khong the gui tin nhan moi");
        }

        String trimmedContent = normalizeContent(content);
        GroupChatMessage message = GroupChatMessage.builder()
                .group(group)
                .sender(sender)
                .content(trimmedContent)
                .build();

        GroupChatMessage saved = groupChatMessageRepository.save(message);
        notifyGroupMessage(saved);
        log.info("[GroupChat] Saved message successfully");
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ChatMessageResponse> getFamilyMessages(Long familyId, Long requesterId, Pageable pageable) {
        requirePositiveId(familyId, "Mã gia đình không hợp lệ");
        requirePositiveId(requesterId, "Mã người yêu cầu không hợp lệ");
        // Kiểm tra người yêu cầu có phải thành viên không
        boolean isMember = familyMemberRepository.existsByFamilyIdAndUserId(familyId, requesterId);
        if (!isMember) {
            throw new BadRequestException("Bạn không phải thành viên của gia đình này.");
        }

        return chatMessageRepository
                .findByFamilyId(familyId, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ChatMessageResponse> getGroupMessages(Long groupId, Long requesterId, Pageable pageable) {
        requirePositiveId(groupId, "Mã nhóm không hợp lệ");
        requirePositiveId(requesterId, "Mã người yêu cầu không hợp lệ");
        User requester = userRepository.findById(requesterId)
                .orElseThrow(() -> new ResourceNotFoundException("User", requesterId));
        chatGroupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatGroup", groupId));
        ensureCanEnterGroup(groupId, requester);

        return groupChatMessageRepository
                .findByGroupId(groupId, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional
    public void reportGroupMessage(Long messageId, Long reporterId, String reason) {
        requirePositiveId(messageId, "Mã tin nhắn không hợp lệ");
        requirePositiveId(reporterId, "Mã người báo cáo không hợp lệ");
        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new ResourceNotFoundException("User", reporterId));
        GroupChatMessage message = groupChatMessageRepository.findByIdForUpdate(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("GroupChatMessage", messageId));
        ChatGroup group = message.getGroup();
        if (group == null) {
            throw new ResourceNotFoundException("ChatGroup", "messageId", messageId.toString());
        }
        ensureCanEnterGroup(group.getId(), reporter);
        if (reportTicketRepository.existsByReporterIdAndReportedChatMessageIdAndStatus(
                reporterId, messageId, com.medicare.backend.features.community.enums.ReportStatus.PENDING)) {
            throw new BadRequestException("Bạn đã báo cáo tin nhắn này");
        }

        String trimmedReason = normalizeContent(reason);
        reportTicketRepository.save(ReportTicket.builder()
                .reportedChatMessage(message)
                .reporter(reporter)
                .reason(trimmedReason)
                .build());
    }

    // ─── Private Mapper ───────────────────────────────────────────────────────

    private ChatMessageResponse toResponse(ChatMessage msg) {
        User sender = msg.getSender();
        return ChatMessageResponse.builder()
                .id(msg.getId())
                .text(msg.getContent())
                .createdAt(msg.getCreatedAt())
                .user(ChatMessageResponse.ChatUserDto.builder()
                        .id(sender.getId())
                        .name(sender.getFullName())
                        .avatar(sender.getAvatarUrl())
                        .role(sender.getRole() != null ? sender.getRole().name() : null)
                        .build())
                .build();
    }

    private ChatMessageResponse toResponse(GroupChatMessage msg) {
        User sender = msg.getSender();
        return ChatMessageResponse.builder()
                .id(msg.getId())
                .text(msg.getContent())
                .createdAt(msg.getCreatedAt())
                .user(ChatMessageResponse.ChatUserDto.builder()
                        .id(sender.getId())
                        .name(sender.getFullName())
                        .avatar(sender.getAvatarUrl())
                        .role(sender.getRole() != null ? sender.getRole().name() : null)
                        .build())
                .build();
    }

    private void ensureCanEnterGroup(Long groupId, User user) {
        boolean isMember = userGroupMembershipRepository.existsByGroupIdAndUserId(groupId, user.getId());
        if (!isMember && user.getRole() != Role.ADMIN) {
            throw new BadRequestException("Bạn không phải thành viên của gia đình này.");
        }
    }

    private void notifyFamilyMessage(ChatMessage message) {
        List<User> recipients = familyMemberRepository.findAllByFamilyIdWithUser(message.getFamily().getId()).stream()
                .map(FamilyMember::getUser)
                .filter(user -> !user.getId().equals(message.getSender().getId()))
                .toList();

        notificationService.createNotificationForUsers(
                recipients,
                "Tin nhắn gia đình mới",
                displayName(message.getSender()) + ": " + preview(message.getContent()),
                NotificationType.CHAT,
                "FAMILY_CHAT",
                message.getFamily().getId()
        );
    }

    private void notifyGroupMessage(GroupChatMessage message) {
        List<User> recipients = userGroupMembershipRepository
                .findAllByGroupIdWithUserOrderByGroupRoleDescJoinedAtAsc(message.getGroup().getId()).stream()
                .map(UserGroupMembership::getUser)
                .filter(user -> user != null && !user.getId().equals(message.getSender().getId()))
                .toList();

        notificationService.createNotificationForUsers(
                recipients,
                "Tin nhắn nhóm mới",
                displayName(message.getSender()) + ": " + preview(message.getContent()),
                NotificationType.CHAT,
                "GROUP_CHAT",
                message.getGroup().getId()
        );
    }

    private String displayName(User user) {
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName().trim();
        }
        return user.getEmail();
    }

    private String preview(String content) {
        if (content.length() <= 80) {
            return content;
        }
        return content.substring(0, 77) + "...";
    }

    private String normalizeContent(String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Nội dung tin nhắn không được để trống");
        }
        if (content.length() > MAX_MESSAGE_LENGTH) {
            throw new BadRequestException("Nội dung tin nhắn không được vượt quá 2000 ký tự");
        }
        return content.trim();
    }

    private void requirePositiveId(Long id, String message) {
        if (id == null || id <= 0) {
            throw new BadRequestException(message);
        }
    }
}
