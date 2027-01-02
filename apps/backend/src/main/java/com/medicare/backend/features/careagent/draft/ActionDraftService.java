package com.medicare.backend.features.careagent.draft;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prepares actions for review. Only the creator can see a draft, and only while they may still write. */
@Service
@RequiredArgsConstructor
public class ActionDraftService {

    private static final Duration LIFETIME = Duration.ofHours(24);
    private static final int MAX_MEDICINES = 30;

    private final ActionDraftRepository drafts;
    private final PrescriptionCheckService checks;
    private final FamilySecurityUtil familySecurityUtil;

    @Transactional
    public ActionDraftResponse create(Long profileId, Long familyId, CreateActionDraftRequest request) {
        familySecurityUtil.checkCanWriteHealthProfile(profileId);
        requireMatchingContent(request);
        Long userId = familySecurityUtil.getCurrentUser().getId();
        if (request.replacesDraftId() != null) {
            cancelReplaced(request, profileId, userId);
        }
        ActionDraft draft = drafts.saveAndFlush(ActionDraft.builder()
                .creatorUserId(userId)
                .healthProfileId(profileId)
                .familyId(familyId)
                .type(request.type())
                .status(ActionDraftStatus.PENDING)
                .payload(new ActionDraftPayload(request.medications(), request.followUp()))
                .expiresAt(Instant.now().plus(LIFETIME))
                .build());
        return toResponse(draft);
    }

    @Transactional(readOnly = true)
    public ActionDraftResponse get(Long draftId) {
        ActionDraft draft = drafts.findById(draftId).orElseThrow(() -> notFound(draftId));
        requireAccess(draft);
        return toResponse(draft);
    }

    @Transactional
    public ActionDraftResponse cancel(Long draftId) {
        ActionDraft draft = drafts.findByIdForUpdate(draftId).orElseThrow(() -> notFound(draftId));
        requireAccess(draft);
        if (draft.getStatus() == ActionDraftStatus.CONFIRMED) {
            throw alreadySaved();
        }
        if (draft.statusAt(Instant.now()) == ActionDraftStatus.PENDING) {
            draft.setStatus(ActionDraftStatus.CANCELLED);
        }
        return toResponse(draft);
    }

    private void cancelReplaced(CreateActionDraftRequest request, Long profileId, Long userId) {
        Long id = request.replacesDraftId();
        ActionDraft replaced = drafts.findByIdForUpdate(id)
                .filter(draft -> draft.getCreatorUserId().equals(userId)
                        && draft.getHealthProfileId().equals(profileId)
                        && draft.getType() == request.type())
                .orElseThrow(() -> notFound(id));
        if (replaced.getStatus() == ActionDraftStatus.CONFIRMED) {
            throw alreadySaved();
        }
        if (replaced.getStatus() == ActionDraftStatus.PENDING) {
            replaced.setStatus(ActionDraftStatus.CANCELLED);
        }
    }

    private void requireAccess(ActionDraft draft) {
        if (!draft.getCreatorUserId().equals(familySecurityUtil.getCurrentUser().getId())) {
            throw notFound(draft.getId());
        }
        familySecurityUtil.checkCanWriteHealthProfile(draft.getHealthProfileId());
    }

    private static void requireMatchingContent(CreateActionDraftRequest request) {
        List<CreateMedicationRequest> medicines =
                request.medications() == null ? List.of() : request.medications();
        boolean matches = request.type() != null && switch (request.type()) {
            case MEDICATION_BATCH -> !medicines.isEmpty()
                    && medicines.size() <= MAX_MEDICINES
                    && request.followUp() == null;
            case FOLLOW_UP_BOOKING -> medicines.isEmpty() && request.followUp() != null;
        };
        if (!matches) {
            throw new BadRequestException("Nội dung bản nháp không hợp lệ.");
        }
    }

    private ActionDraftResponse toResponse(ActionDraft draft) {
        ActionDraftStatus status = draft.statusAt(Instant.now());
        PrescriptionCheckResult check =
                status == ActionDraftStatus.PENDING && draft.getType() == ActionDraftType.MEDICATION_BATCH
                        ? checks.check(draft.getHealthProfileId(), medicineNames(draft))
                        : null;
        return toResponse(draft, status, check);
    }

    static ActionDraftResponse toResponse(
            ActionDraft draft, ActionDraftStatus status, PrescriptionCheckResult check) {
        return new ActionDraftResponse(draft.getId(), draft.getType(), status, draft.getHealthProfileId(),
                draft.getExpiresAt(), draft.getPayload().medications(), draft.getPayload().followUp(),
                check, draft.getResultIds());
    }

    static List<String> medicineNames(ActionDraft draft) {
        return draft.getPayload().medications().stream().map(CreateMedicationRequest::getMedicineName).toList();
    }

    static ResourceNotFoundException notFound(Long draftId) {
        return new ResourceNotFoundException("ActionDraft", "id", String.valueOf(draftId));
    }

    private static DuplicateResourceException alreadySaved() {
        return DuplicateResourceException.forUser("Đơn này đã được lưu.");
    }
}
