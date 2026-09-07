package com.medicare.backend.features.family.util;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UnauthorizedException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.healthprofile.repository.ProfilePrivacyGrantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class FamilySecurityUtil {

    private final UserRepository userRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final ProfilePrivacyGrantRepository profilePrivacyGrantRepository;

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || "anonymousUser".equals(authentication.getName())) {
            throw new UnauthorizedException("Vui lòng đăng nhập");
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Vui lòng đăng nhập"));
    }

    public void checkUserBelongsToFamily(Long familyId) {
        if (familyId == null || familyId <= 0L) {
            throw new AccessDeniedException("Gia đình không hợp lệ");
        }
        checkUserBelongsToFamily(familyId, getCurrentUser());
    }

    private void checkUserBelongsToFamily(Long familyId, User currentUser) {
        if (familyId == null || familyId <= 0L) {
            throw new AccessDeniedException("Gia đình không hợp lệ");
        }
        boolean belongs = familyMemberRepository.findByFamilyIdAndUserId(familyId, currentUser.getId()).isPresent();
        if (!belongs) {
            throw new AccessDeniedException("Bạn không có quyền truy cập gia đình này");
        }
    }

    public HealthProfile checkCanReadHealthProfile(Long profileId) {
        if (profileId == null || profileId <= 0L) {
            throw new AccessDeniedException("Hồ sơ sức khỏe không hợp lệ");
        }

        User currentUser = getCurrentUser();
        HealthProfile profile = healthProfileRepository.findByIdAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));
        return checkCanReadHealthProfile(profile, currentUser);
    }

    /** Authorizes an already loaded profile without repeating user/profile queries. */
    public HealthProfile checkCanReadHealthProfile(HealthProfile profile, User currentUser) {
        if (profile == null || currentUser == null) {
            throw new AccessDeniedException("Hồ sơ sức khỏe không hợp lệ");
        }

        Long activeFamilyId = FamilyRequestContext.getFamilyId();
        if (profile.getFamily() != null) {
            if (activeFamilyId != null && !activeFamilyId.equals(profile.getFamily().getId())) {
                throw new AccessDeniedException("Bạn không có quyền xem hồ sơ sức khỏe trong gia đình hiện tại");
            }

            boolean belongs = familyMemberRepository
                    .findByFamilyIdAndUserId(profile.getFamily().getId(), currentUser.getId())
                    .isPresent();
            if (!belongs) {
                throw new AccessDeniedException("Bạn không có quyền xem hồ sơ sức khỏe này");
            }
            return profile;
        }

        if (profile.getUser() == null) {
            throw new AccessDeniedException("Hồ sơ không hợp lệ");
        }

        if (profile.getUser().getId().equals(currentUser.getId())) {
            return profile;
        }

        // A selected family scopes shared personal-profile grants. Without a selected
        // family, retain the legacy any-family behavior for backward compatibility.
        List<Long> familyIds = familyMemberRepository.findAllByUserIdWithFamily(currentUser.getId()).stream()
                .filter(fm -> fm.getFamily() != null && fm.getFamily().getId() != null)
                .map(fm -> fm.getFamily().getId())
                .distinct()
                .toList();

        boolean hasActiveGrant;
        if (activeFamilyId != null) {
            if (!familyIds.contains(activeFamilyId)) {
                throw new AccessDeniedException("Bạn không thuộc gia đình hiện tại");
            }
            hasActiveGrant = profilePrivacyGrantRepository
                    .existsByProfileIdAndFamilyIdAndRevokedAtIsNull(profile.getId(), activeFamilyId);
        } else {
            hasActiveGrant = !familyIds.isEmpty() && profilePrivacyGrantRepository
                    .existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(profile.getId(), familyIds);
        }

        if (!hasActiveGrant) {
            throw new AccessDeniedException("Bạn không có quyền xem hồ sơ sức khỏe cá nhân này");
        }
        return profile;
    }

    public void checkCanReadHealthProfileInFamily(Long profileId, Long familyId) {
        if (profileId == null || profileId <= 0L || familyId == null || familyId <= 0L) {
            throw new AccessDeniedException("Cần có thông tin gia đình và hồ sơ sức khỏe");
        }

        User currentUser = getCurrentUser();
        HealthProfile profile = healthProfileRepository.findByIdAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));
        checkCanReadHealthProfileInFamily(profile, familyId, currentUser);
    }

    public void checkCanReadHealthProfileInFamily(HealthProfile profile, Long familyId) {
        if (profile == null || familyId == null || familyId <= 0L) {
            throw new AccessDeniedException("Cần có thông tin gia đình và hồ sơ sức khỏe");
        }

        checkCanReadHealthProfileInFamily(profile, familyId, getCurrentUser());
    }

    /** Authorizes a preloaded profile using the already resolved principal. */
    public void checkCanReadHealthProfileInFamily(HealthProfile profile, Long familyId, User currentUser) {
        if (profile == null || familyId == null || familyId <= 0L || currentUser == null) {
            throw new AccessDeniedException("Cần có thông tin gia đình và hồ sơ sức khỏe");
        }

        checkUserBelongsToFamily(familyId, currentUser);
        checkCanReadHealthProfileInFamilyRules(profile, familyId, currentUser);
    }

    private void checkCanReadHealthProfileInFamilyRules(
            HealthProfile profile,
            Long familyId,
            User currentUser) {

        if (profile.getFamily() != null) {
            if (!profile.getFamily().getId().equals(familyId)) {
                throw new AccessDeniedException("Hồ sơ sức khỏe không thuộc gia đình này");
            }
            return;
        }

        if (profile.getUser() == null) {
            throw new AccessDeniedException("Hồ sơ không hợp lệ");
        }
        if (profile.getUser().getId().equals(currentUser.getId())) {
            return;
        }
        if (!profilePrivacyGrantRepository.existsByProfileIdAndFamilyIdAndRevokedAtIsNull(profile.getId(), familyId)) {
            throw new AccessDeniedException("Bạn không có quyền xem hồ sơ sức khỏe này trong gia đình");
        }
    }

    public void checkCanWriteHealthProfile(Long profileId) {
        if (profileId == null || profileId <= 0L) {
            throw new AccessDeniedException("Hồ sơ sức khỏe không hợp lệ");
        }

        User currentUser = getCurrentUser();
        HealthProfile profile = healthProfileRepository.findByIdAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));

        // 1. Current user's own profile
        if (profile.getUser() != null && profile.getUser().getId().equals(currentUser.getId())) {
            return;
        }

        // 2. Dependent profile in a family the current user belongs to
        if (profile.getUser() == null && profile.getFamily() != null) {
            Long contextFamilyId = FamilyRequestContext.getFamilyId();
            if (contextFamilyId != null && !contextFamilyId.equals(profile.getFamily().getId())) {
                throw new AccessDeniedException("Bạn không có quyền chỉnh sửa hồ sơ này");
            }

            boolean canManageDependent = familyMemberRepository
                    .findByFamilyIdAndUserId(profile.getFamily().getId(), currentUser.getId())
                    .map(member -> member.getRole() == FamilyRole.OWNER || member.getRole() == FamilyRole.ADMIN)
                    .orElse(false);
            if (canManageDependent) {
                return;
            }
        }

        throw new AccessDeniedException("Bạn không có quyền chỉnh sửa. Chỉ có thể chỉnh sửa hồ sơ cá nhân hoặc người phụ thuộc.");
    }

    public void checkHealthProfileBelongsToFamily(Long profileId, Long familyId) {
        if (profileId == null || profileId <= 0L || familyId == null || familyId <= 0L) {
            throw new AccessDeniedException("Cần có thông tin gia đình và hồ sơ sức khỏe");
        }

        checkUserBelongsToFamily(familyId);
        HealthProfile profile = checkCanReadHealthProfile(profileId);

        if (profile.getFamily() == null || !profile.getFamily().getId().equals(familyId)) {
            throw new AccessDeniedException("Hồ sơ sức khỏe không thuộc gia đình này");
        }
    }

    public List<Long> getFamilyIdsForProfile(HealthProfile profile) {
        List<Long> familyIds = new ArrayList<>();
        if (profile == null) {
            return familyIds;
        }
        if (profile.getFamily() != null) {
            familyIds.add(profile.getFamily().getId());
        } else if (profile.getUser() != null) {
            for (FamilyMember familyMember : familyMemberRepository.findAllByUserIdWithFamily(profile.getUser().getId())) {
                if (familyMember.getFamily() != null && familyMember.getFamily().getId() != null) {
                    familyIds.add(familyMember.getFamily().getId());
                }
            }
        }
        return familyIds.stream().distinct().toList();
    }
}
