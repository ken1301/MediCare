package com.medicare.backend.features.booking.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.security.AuthenticationContext;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.medicare.backend.features.booking.dto.response.ConsultationMessageResponse;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.entity.ConsultationMessage;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationMessageRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.booking.service.ConsultationMessageService;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ConsultationMessageServiceImpl implements ConsultationMessageService {

    private final ConsultationMessageRepository consultationMessageRepository;
    private final ConsultationThreadRepository consultationThreadRepository;
    private final BookingRequestRepository bookingRequestRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final FamilySecurityUtil familySecurityUtil;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    private static final int MAX_MESSAGE_LENGTH = 4000;

    @Override
    @Transactional(readOnly = true)
    public List<ConsultationMessageResponse> getMessages(Long threadId) {
        requirePositiveThreadId(threadId);

        User currentUser = getCurrentUser();
        ConsultationThread thread = getThreadAndValidateAccess(threadId, currentUser);
        ensureDoctorCanReadHistory(thread, currentUser);

        return consultationMessageRepository.findAllByThreadIdOrderByCreatedAtAscIdAsc(thread.getId())
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConsultationMessageResponse> getMessagesPage(Long threadId, Pageable pageable) {
        requirePositiveThreadId(threadId);

        User currentUser = getCurrentUser();
        ConsultationThread thread = getThreadAndValidateAccess(threadId, currentUser);
        ensureDoctorCanReadHistory(thread, currentUser);

        return PageResponse.of(consultationMessageRepository
                .findLatestPageByThreadId(thread.getId(), pageable)
                .map(this::mapToResponse));
    }

    @Override
    @Transactional
    public ConsultationMessageResponse sendMessage(Long threadId, SendConsultationMessageRequest request) {
        requirePositiveThreadId(threadId);
        if (request == null) {
            throw new BadRequestException("Consultation message request is required");
        }

        User currentUser = getCurrentUser();
        ConsultationThread thread = getThreadAndValidateAccess(threadId, currentUser);
        ensureDoctorCanMessage(thread, currentUser);

        // Ignore newer pending/rejected follow-ups when evaluating the thread's message gate.
        BookingRequest booking = bookingRequestRepository.findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
            thread.getId(), 
            BookingRequestType.ONLINE_CHAT,
            List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED, BookingStatus.COMPLETED)
        ).orElseThrow(() -> new BadRequestException("Không tìm thấy phiên tư vấn trực tuyến cho luồng này."));

        if (booking.getStatus() != BookingStatus.APPROVED && booking.getStatus() != BookingStatus.ACTIVE) {
            throw new BadRequestException("Không thể gửi tin nhắn. Phiên tư vấn đã kết thúc, bị hạn chế hoặc chưa được duyệt.");
        }

        String content = normalizeContent(request.getContent());

        ConsultationMessage message = ConsultationMessage.builder()
                .thread(thread)
                .sender(currentUser)
                .content(content)
                // .createdAt will be set by AuditingEntityListener, but let's be safe for immediate response if needed
                .build();

        ConsultationMessage saved = consultationMessageRepository.save(message);
        notifyConsultationMessage(saved, booking);

        // STOMP requires returning mapped DTO right away, if Auditing hasn't flushed createdAt may be null until commit.
        // We handle this in mapToResponse.

        return mapToResponse(saved);
    }

    private User getCurrentUser() {
        String email = AuthenticationContext.requireName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
    }

    private void requirePositiveThreadId(Long threadId) {
        if (threadId == null || threadId <= 0) {
            throw new BadRequestException("Consultation thread id must be positive");
        }
    }

    private ConsultationThread getThreadAndValidateAccess(Long threadId, User user) {
        ConsultationThread thread = consultationThreadRepository.findById(threadId)
                .orElseThrow(() -> new ResourceNotFoundException("ConsultationThread", "id", threadId.toString()));

        if (!thread.getPatient().getId().equals(user.getId()) && !thread.getDoctor().getId().equals(user.getId())) {
            throw new BadRequestException("Bạn không có quyền truy cập vào luồng tư vấn này.");
        }

        if (thread.getPatient().getId().equals(user.getId())) {
            if (thread.getHealthProfile() == null) {
                throw new AccessDeniedException("Luồng tư vấn chưa được gắn với hồ sơ sức khỏe");
            }
            if (thread.getHealthProfile().getDeletedAt() != null) {
                throw new AccessDeniedException("Hồ sơ sức khỏe này không còn khả dụng");
            }
            familySecurityUtil.checkCanReadHealthProfile(thread.getHealthProfile(), user);
        }

        return thread;
    }

    private void ensureDoctorCanMessage(ConsultationThread thread, User user) {
        if (!doctorCredentialPolicy.isEligibleDoctor(thread.getDoctor())) {
            throw new AccessDeniedException("Phiên tư vấn không còn được phép do hồ sơ bác sĩ hết hạn hoặc chưa đủ điều kiện");
        }
        if (thread.getDoctor().getId().equals(user.getId())
                && (user.getRole() != Role.DOCTOR || !Boolean.TRUE.equals(user.getIsActive()))) {
            throw new AccessDeniedException("Tài khoản bác sĩ không còn được phép nhắn tin");
        }
    }

    private void ensureDoctorCanReadHistory(ConsultationThread thread, User user) {
        // Patients retain read-only access to their existing history. The assigned
        // doctor remains subject to current credential eligibility, even for reads.
        if (thread.getDoctor().getId().equals(user.getId())
                && !doctorCredentialPolicy.isEligibleDoctor(thread.getDoctor())) {
            throw new AccessDeniedException("Quyền truy cập lịch sử tư vấn của bác sĩ đã hết hạn");
        }
    }

    private void notifyConsultationMessage(ConsultationMessage message, BookingRequest booking) {
        ConsultationThread thread = message.getThread();
        User recipient = thread.getPatient().getId().equals(message.getSender().getId())
                ? thread.getDoctor()
                : thread.getPatient();

        notificationService.createNotificationForUser(
                recipient,
                "Tin nhắn tư vấn mới",
                "Bạn có tin nhắn tư vấn mới.",
                NotificationType.CHAT,
                "BOOKING_REQUEST",
                booking.getId()
        );
    }

    private String normalizeContent(String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Nội dung tin nhắn không được để trống");
        }
        if (content.length() > MAX_MESSAGE_LENGTH) {
            throw new BadRequestException("Nội dung tin nhắn không được vượt quá 4000 ký tự");
        }
        return content.trim();
    }

    private ConsultationMessageResponse mapToResponse(ConsultationMessage message) {
        return ConsultationMessageResponse.builder()
                .id(message.getId())
                .threadId(message.getThread().getId())
                .senderId(message.getSender().getId())
                .senderName(message.getSender().getFullName())
                .senderAvatarUrl(message.getSender().getAvatarUrl())
                .content(message.getContent())
                .createdAt(message.getCreatedAt() != null ? message.getCreatedAt() : Instant.now())
                .build();
    }
}
