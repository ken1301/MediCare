package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;

@Service
public class AiChatPolicyService {

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatConsentRepository consentRepository;

    @Value("${app.ai.chat.notice-version:ai-chat-notice.v1}")
    private String currentNoticeVersion = "ai-chat-notice.v1";

    public AiChatPolicyService(
            FamilySecurityUtil familySecurityUtil,
            AiChatConsentRepository consentRepository) {
        this.familySecurityUtil = familySecurityUtil;
        this.consentRepository = consentRepository;
    }

    public AiChatAuthorization authorizeRequest(User user, ChatMode mode, Long profileId) {
        requireUserRole(user);
        validateModeAndProfile(mode, profileId);

        Long familyId = FamilyRequestContext.getFamilyId();

        HealthProfile profile = null;
        AiChatConsent profileConsent = null;
        if (mode.needsProfile()) {
            profile = requireGrantableProfile(user, profileId);
            Long profileFamilyId = profile.getFamily() == null ? null : profile.getFamily().getId();
            if (familyId != null && profileFamilyId != null && !familyId.equals(profileFamilyId)) {
                throw new AccessDeniedException("Profile access denied");
            }
            if (familyId == null && profileFamilyId != null) {
                familyId = profileFamilyId;
            }
            profileConsent = findActiveConsent(
                    user.getId(), profilePurpose(mode), profileId, familyId);
            if (profileConsent.getDataCategories() == null || profileConsent.getDataCategories().isEmpty()) {
                throw new AccessDeniedException("Profile AI consent is required");
            }
        }

        AiChatConsent messageConsent = findActiveConsent(
                user.getId(), AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, null, familyId);
        if (messageConsent.getDataCategories() != null && !messageConsent.getDataCategories().isEmpty()) {
            throw new AccessDeniedException("Chat message consent is invalid");
        }
        return new AiChatAuthorization(mode, familyId, profile, messageConsent, profileConsent);
    }

    /** A user may grant AI access to their own profile or to a dependent they manage. */
    public Long authorizeProfileGrant(User user, Long profileId) {
        requireUserRole(user);
        if (profileId == null || profileId <= 0) {
            throw new BadRequestException("A profile is required for profile consent");
        }
        HealthProfile profile = requireGrantableProfile(user, profileId);
        Long contextFamilyId = FamilyRequestContext.getFamilyId();
        Long profileFamilyId = profile.getFamily() == null ? null : profile.getFamily().getId();
        if (contextFamilyId != null) {
            if (profileFamilyId != null && !contextFamilyId.equals(profileFamilyId)) {
                throw new AccessDeniedException("Profile access denied");
            }
            return contextFamilyId;
        }
        return profileFamilyId;
    }

    public AiChatAuthorization authorizeSession(User user, AiChatSession session) {
        requireUserRole(user);
        if (session == null || !"ACTIVE".equals(session.getStatus())) {
            throw new AiChatContextMismatchException();
        }
        ChatMode mode;
        try {
            mode = ChatMode.valueOf(session.getMode());
        } catch (Exception legacyOrInvalid) {
            throw new AiChatContextMismatchException();
        }

        Long profileId = session.getSubjectProfile() == null ? null : session.getSubjectProfile().getId();
        if (!Objects.equals(session.getFamily() == null ? null : session.getFamily().getId(),
                FamilyRequestContext.getFamilyId())) {
            throw new AiChatContextMismatchException();
        }

        AiChatAuthorization authorization = authorizeRequest(user, mode, profileId);
        if (!sameConsent(session.getMessageConsent(), authorization.messageConsent())
                || !sameOptionalConsent(session.getProfileConsent(), authorization.profileConsent())
                || !Objects.equals(session.getNoticeVersion(), sessionNoticeVersion(authorization))) {
            throw new AiChatContextMismatchException();
        }
        return authorization;
    }

    public void validateModeAndProfile(ChatMode mode, Long profileId) {
        if (mode == null) {
            throw new BadRequestException("Chat mode is required");
        }
        if ((mode == ChatMode.GENERAL && profileId != null)
                || (mode.needsProfile() && (profileId == null || profileId <= 0))) {
            throw new BadRequestException("Chat mode and profile scope do not match");
        }
    }

    private AiChatConsentPurpose profilePurpose(ChatMode mode) {
        return mode == ChatMode.AGENT
                ? AiChatConsentPurpose.AI_AGENT_ASSIST
                : AiChatConsentPurpose.AI_CHAT_PROFILE_CONTEXT;
    }

    private HealthProfile requireGrantableProfile(User user, Long profileId) {
        HealthProfile profile = familySecurityUtil.checkCanReadHealthProfile(profileId);
        boolean ownAccount = profile.getUser() != null
                && user.getId() != null
                && user.getId().equals(profile.getUser().getId());
        if (ownAccount && !Boolean.TRUE.equals(profile.getIsChild())) {
            return profile;
        }
        boolean dependent = profile.getUser() == null || (ownAccount && Boolean.TRUE.equals(profile.getIsChild()));
        if (dependent && profile.getFamily() != null) {
            // Demo policy for synthetic data (Đồ án 1): whoever may edit a
            // dependent's record (family OWNER/ADMIN) may also let the AI read
            // it. Read-only members are refused. A child profile kept under the
            // grantor's own account (as the demo seed does) counts as a dependent;
            // one under another account never does. A real representation policy
            // must be approved before real data.
            familySecurityUtil.checkCanWriteHealthProfile(profileId);
            return profile;
        }
        throw new AccessDeniedException("Profile AI consent is unavailable for this profile");
    }

    private AiChatConsent findActiveConsent(
            Long grantorId,
            AiChatConsentPurpose purpose,
            Long profileId,
            Long familyId) {
        return consentRepository
                .findFirstByGrantorIdAndPurposeAndSubjectProfileIdAndFamilyIdAndNoticeVersionAndRevokedAtIsNullAndExpiresAtAfterOrderByGrantedAtDesc(
                        grantorId, purpose, profileId, familyId, currentNoticeVersion, Instant.now())
                .orElseThrow(() -> new AccessDeniedException("Required AI chat consent is missing or inactive"));
    }

    private void requireUserRole(User user) {
        if (user == null || user.getId() == null || user.getRole() != Role.USER) {
            throw new AccessDeniedException("AI chat is available to user accounts only");
        }
    }

    private boolean sameConsent(AiChatConsent sessionConsent, AiChatConsent activeConsent) {
        return sessionConsent != null && activeConsent != null
                && Objects.equals(sessionConsent.getId(), activeConsent.getId());
    }

    /** A GENERAL session has no profile consent, and neither does its request. */
    private boolean sameOptionalConsent(AiChatConsent sessionConsent, AiChatConsent activeConsent) {
        if (sessionConsent == null || activeConsent == null) {
            return sessionConsent == null && activeConsent == null;
        }
        return sameConsent(sessionConsent, activeConsent);
    }

    private String sessionNoticeVersion(AiChatAuthorization authorization) {
        return authorization.profileConsent() == null
                ? authorization.messageConsent().getNoticeVersion()
                : authorization.profileConsent().getNoticeVersion();
    }
}
