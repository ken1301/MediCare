package com.medicare.backend.features.careagent.draft;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.careagent.check.CheckFindingCode;
import com.medicare.backend.features.careagent.check.PrescriptionCheckResult;
import com.medicare.backend.features.careagent.check.PrescriptionCheckService;
import com.medicare.backend.features.careagent.dto.ActionDraftResponse;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.FollowUpBooking;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.repository.MedicationRepository;
import com.medicare.backend.features.medication.service.MedicationService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checks everything again and saves all of a draft or none of it. Repeating it returns the first result. */
@Service
@RequiredArgsConstructor
public class ActionDraftConfirmService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_NOTE_LENGTH = 2000;

    private final ActionDraftRepository drafts;
    private final HealthProfileRepository profiles;
    private final FamilySecurityUtil familySecurityUtil;
    private final PrescriptionCheckService checks;
    private final MedicationService medicationService;
    private final MedicationRepository medications;
    private final BookingService bookings;

    @Transactional
    public ActionDraftResponse confirm(Long draftId, ConfirmActionDraftRequest request) {
        ActionDraft draft = drafts.findByIdForUpdate(draftId)
                .filter(row -> row.getCreatorUserId().equals(familySecurityUtil.getCurrentUser().getId()))
                .orElseThrow(() -> ActionDraftService.notFound(draftId));
        Long profileId = draft.getHealthProfileId();
        // Locked before anything else reads the profile: two drafts for one person run one after the
        // other, and the check below sees the allergy status as it is now.
        profiles.findByIdForUpdateAndDeletedAtIsNull(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", String.valueOf(profileId)));
        familySecurityUtil.checkCanWriteHealthProfile(profileId);

        ActionDraftStatus status = draft.statusAt(Instant.now());
        if (status == ActionDraftStatus.CONFIRMED) {
            return ActionDraftService.toResponse(draft, status, null);
        }
        if (status != ActionDraftStatus.PENDING) {
            throw DuplicateResourceException.forUser("Bản nháp đã hết hạn hoặc đã hủy. Vui lòng tạo lại.");
        }

        draft.setResultIds(switch (draft.getType()) {
            case MEDICATION_BATCH -> saveMedicines(draft, request);
            case FOLLOW_UP_BOOKING -> List.of(sendBooking(draft, request.booking()));
        });
        draft.setStatus(ActionDraftStatus.CONFIRMED);
        draft.setConfirmedAt(Instant.now());
        return ActionDraftService.toResponse(draft, ActionDraftStatus.CONFIRMED, null);
    }

    private List<Long> saveMedicines(ActionDraft draft, ConfirmActionDraftRequest request) {
        PrescriptionCheckResult check =
                checks.check(draft.getHealthProfileId(), ActionDraftService.medicineNames(draft));
        if (!check.checkHash().equals(request.acceptedCheckHash())) {
            throw DuplicateResourceException.forUser("Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.");
        }
        List<Integer> acknowledged =
                request.acknowledgedAllergyItems() == null ? List.of() : request.acknowledgedAllergyItems();
        boolean allAcknowledged = check.items().stream()
                .filter(item -> item.findings().stream()
                        .anyMatch(finding -> finding.code() == CheckFindingCode.ALLERGY_MATCH))
                .allMatch(item -> acknowledged.contains(item.index()));
        if (!allAcknowledged) {
            throw new BadRequestException("Vui lòng xác nhận đã hỏi bác sĩ hoặc dược sĩ về thuốc khớp dị ứng.");
        }
        draft.setConfirmedCheck(check);
        // No idempotency key: the locked draft can only become CONFIRMED together with these rows.
        return draft.getPayload().medications().stream()
                .map(medicine -> medicationService.createMedication(draft.getHealthProfileId(), medicine).getId())
                .toList();
    }

    private Long sendBooking(ActionDraft draft, FollowUpBooking booking) {
        if (booking == null) {
            throw new BadRequestException("Vui lòng chọn bác sĩ và hình thức khám.");
        }
        CreateBookingRequest request = new CreateBookingRequest();
        request.setClientRequestId("action-draft-" + draft.getId());
        request.setDoctorId(booking.doctorId());
        request.setHealthProfileId(draft.getHealthProfileId());
        request.setFamilyId(draft.getFamilyId());
        request.setRequestType(booking.requestType());
        if (booking.requestType() == BookingRequestType.OFFLINE_CLINIC) {
            request.setPreferredAt(booking.preferredAt());
        }
        request.setPreferredTimeNote(booking.preferredTimeNote());
        request.setNote(note(draft, booking));
        return bookings.createBookingRequest(request).getId();
    }

    private String note(ActionDraft draft, FollowUpBooking booking) {
        FollowUpDraft followUp = draft.getPayload().followUp();
        LocalDate prescribed = followUp.prescriptionDate();
        List<String> lines = new ArrayList<>();
        if (prescribed != null) {
            lines.add("Tái khám theo đơn ngày " + prescribed.format(DAY) + ".");
        } else if (followUp.suggestion() != null) {
            lines.add("Yêu cầu khám soạn cùng trợ lý MediCare.");
        } else {
            lines.add("Tái khám theo đơn thuốc đã quét.");
        }
        if (booking.message() != null && !booking.message().isBlank()) {
            lines.add(booking.message().trim());
        }
        if (booking.shareMedicines()) {
            String names = medications
                    .findCurrentByHealthProfileId(draft.getHealthProfileId(), LocalDate.now(BUSINESS_ZONE)).stream()
                    .map(Medication::getMedicineName)
                    .collect(Collectors.joining("; "));
            if (!names.isEmpty()) {
                lines.add("Thuốc đang dùng: " + names + ".");
            }
        }
        String note = String.join("\n", lines);
        if (note.length() > MAX_NOTE_LENGTH) {
            throw new BadRequestException("Ghi chú gửi bác sĩ quá dài. Vui lòng rút ngắn.");
        }
        return note;
    }
}
