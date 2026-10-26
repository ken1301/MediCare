package com.medicare.backend.features.doctorverification.service;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Applies the active uploaded-credential rule to doctor-facing capabilities. */
@Component
@RequiredArgsConstructor
public class DoctorCredentialPolicy {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorVerificationAuditRepository doctorVerificationAuditRepository;

    public LocalDate businessDate() {
        return LocalDate.now(BUSINESS_ZONE);
    }

    public boolean isEligibleDoctor(User user) {
        if (user == null || user.getId() == null
                || user.getRole() != Role.DOCTOR
                || !Boolean.TRUE.equals(user.getIsActive())) {
            return false;
        }
        return doctorVerificationRepository.findByUserId(user.getId())
                .map(verification -> isEligibleDoctor(user, verification))
                .orElse(false);
    }

    public boolean isEligibleDoctor(User user, DoctorVerification verification) {
        return user != null
                && user.getRole() == Role.DOCTOR
                && Boolean.TRUE.equals(user.getIsActive())
                && verification != null
                && verification.getUser() != null
                && user.getId() != null
                && user.getId().equals(verification.getUser().getId())
                && isCredentialCurrent(verification, businessDate())
                && hasCurrentApprovalAudit(verification);
    }

    private boolean hasCurrentApprovalAudit(DoctorVerification verification) {
        if (verification.getId() == null) {
            return false;
        }
        DoctorVerificationAudit audit = doctorVerificationAuditRepository
                .findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(verification.getId())
                .orElse(null);
        return audit != null
                && audit.getDecision() == DoctorVerificationDecision.APPROVED
                && "UPLOADED_DOCUMENTS".equals(audit.getReviewMethod())
                && audit.getReviewerUserId() != null
                && java.util.Objects.equals(audit.getCredentialValidUntil(), verification.getCredentialValidUntil())
                && audit.isCredentialNoExpiryConfirmed() == verification.isCredentialNoExpiryConfirmed()
                && java.util.Objects.equals(audit.getCredentialNoExpiryReason(), verification.getCredentialNoExpiryReason())
                && java.util.Objects.equals(audit.getEvidenceDocumentUrl(), verification.getDocumentUrl())
                && java.util.Objects.equals(audit.getEvidenceCertificationNumber(), verification.getCertificationNumber())
                && java.util.Objects.equals(audit.getEvidenceSpecialty(), verification.getSpecialty())
                && java.util.Objects.equals(audit.getEvidenceHospitalName(), verification.getHospitalName());
    }

    public boolean isCredentialCurrent(DoctorVerification verification, LocalDate date) {
        if (verification == null
                || verification.getStatus() != VerificationStatus.APPROVED
                || verification.getDocumentUrl() == null
                || verification.getDocumentUrl().isBlank()
                || verification.getDocumentPurgedAt() != null
                || date == null) {
            return false;
        }

        LocalDate validUntil = verification.getCredentialValidUntil();
        if (validUntil != null) {
            return !verification.isCredentialNoExpiryConfirmed()
                    && verification.getCredentialNoExpiryReason() == null
                    && !validUntil.isBefore(date);
        }

        return verification.isCredentialNoExpiryConfirmed()
                && verification.getCredentialNoExpiryReason() != null
                && !verification.getCredentialNoExpiryReason().isBlank();
    }
}
