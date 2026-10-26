package com.medicare.backend.features.doctorverification;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;

/** Creates an explicit synthetic approval that satisfies the current eligibility contract. */
public final class DoctorCredentialTestFixtures {

    private DoctorCredentialTestFixtures() {}

    public static DoctorVerification persistEligibleDoctor(
            EntityManager entityManager,
            User doctor,
            String certificationNumber,
            String specialty,
            String hospitalName) {
        LocalDate validUntil = LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE).plusYears(1);
        String documentUrl = "/synthetic/doctor-verifications/" + certificationNumber + ".pdf";
        DoctorVerification verification = DoctorVerification.builder()
                .user(doctor)
                .certificationNumber(certificationNumber)
                .specialty(specialty)
                .hospitalName(hospitalName)
                .documentUrl(documentUrl)
                .credentialValidUntil(validUntil)
                .credentialNoExpiryConfirmed(false)
                .status(VerificationStatus.APPROVED)
                .build();
        entityManager.persist(verification);
        entityManager.flush();

        entityManager.persist(approvedAudit(
                verification, validUntil, documentUrl, certificationNumber, specialty, hospitalName));
        entityManager.flush();
        return verification;
    }

    public static DoctorVerification persistEligibleDoctor(
            DoctorVerificationRepository verificationRepository,
            DoctorVerificationAuditRepository auditRepository,
            User doctor,
            String certificationNumber,
            String specialty,
            String hospitalName) {
        LocalDate validUntil = LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE).plusYears(1);
        String documentUrl = "/synthetic/doctor-verifications/" + certificationNumber + ".pdf";
        DoctorVerification verification = verificationRepository.saveAndFlush(DoctorVerification.builder()
                .user(doctor)
                .certificationNumber(certificationNumber)
                .specialty(specialty)
                .hospitalName(hospitalName)
                .documentUrl(documentUrl)
                .credentialValidUntil(validUntil)
                .credentialNoExpiryConfirmed(false)
                .status(VerificationStatus.APPROVED)
                .build());
        auditRepository.saveAndFlush(approvedAudit(
                verification, validUntil, documentUrl, certificationNumber, specialty, hospitalName));
        return verification;
    }

    private static DoctorVerificationAudit approvedAudit(
            DoctorVerification verification,
            LocalDate validUntil,
            String documentUrl,
            String certificationNumber,
            String specialty,
            String hospitalName) {
        return DoctorVerificationAudit.builder()
                .doctorVerificationId(verification.getId())
                .decision(DoctorVerificationDecision.APPROVED)
                .reviewerUserId(999L)
                .decidedAt(Instant.now())
                .reviewMethod("UPLOADED_DOCUMENTS")
                .evidenceDocumentUrl(documentUrl)
                .evidenceCertificationNumber(certificationNumber)
                .evidenceSpecialty(specialty)
                .evidenceHospitalName(hospitalName)
                .verifiedScope(specialty)
                .reviewNotes("Synthetic approved evidence for an isolated test.")
                .credentialValidUntil(validUntil)
                .credentialNoExpiryConfirmed(false)
                .build();
    }
}
