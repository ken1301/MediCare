package com.medicare.backend.features.doctorverification;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DoctorCredentialPolicyTest {

    @Mock
    private DoctorVerificationRepository verificationRepository;

    @Mock
    private DoctorVerificationAuditRepository auditRepository;

    private DoctorCredentialPolicy policy;
    private User doctor;
    private DoctorVerification verification;

    @BeforeEach
    void setUp() {
        policy = new DoctorCredentialPolicy(verificationRepository, auditRepository);
        doctor = User.builder()
                .email("doctor@example.com")
                .fullName("Doctor")
                .role(Role.DOCTOR)
                .isActive(true)
                .build();
        doctor.setId(17L);
        verification = DoctorVerification.builder()
                .user(doctor)
                .certificationNumber("CERT-17")
                .specialty("Pediatrics")
                .hospitalName("City Clinic")
                .documentUrl("/media/doctor-certificate.pdf")
                .status(VerificationStatus.APPROVED)
                .credentialValidUntil(LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE).plusYears(1))
                .build();
        verification.setId(27L);
    }

    @Test
    void credentialIsValidThroughItsExpiryDateAndInvalidTheFollowingDate() {
        LocalDate expiry = verification.getCredentialValidUntil();
        assertTrue(policy.isCredentialCurrent(verification, expiry));
        assertFalse(policy.isCredentialCurrent(verification, expiry.plusDays(1)));
    }

    @Test
    void noExpiryRequiresExplicitConfirmationAndNonblankReason() {
        verification.setCredentialValidUntil(null);
        verification.setCredentialNoExpiryConfirmed(true);
        verification.setCredentialNoExpiryReason("The uploaded credential has no printed expiry date.");
        assertTrue(policy.isCredentialCurrent(verification, LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE)));

        verification.setCredentialNoExpiryReason("   ");
        assertFalse(policy.isCredentialCurrent(verification, LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE)));

        verification.setCredentialValidUntil(LocalDate.of(2030, 5, 31));
        assertFalse(policy.isCredentialCurrent(verification, LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE)));
    }

    @Test
    void legacyApprovedVerificationWithoutLatestDecisionAuditIsIneligible() {
        when(verificationRepository.findByUserId(doctor.getId())).thenReturn(Optional.of(verification));
        when(auditRepository.findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(verification.getId()))
                .thenReturn(Optional.empty());

        assertFalse(policy.isEligibleDoctor(doctor));
    }

    @Test
    void eligibilityRequiresLatestUploadedDocumentApprovalMatchingActiveCredential() {
        DoctorVerificationAudit approval = DoctorVerificationAudit.builder()
                .doctorVerificationId(verification.getId())
                .decision(DoctorVerificationDecision.APPROVED)
                .reviewerUserId(99L)
                .reviewMethod("UPLOADED_DOCUMENTS")
                .evidenceDocumentUrl(verification.getDocumentUrl())
                .evidenceCertificationNumber(verification.getCertificationNumber())
                .evidenceSpecialty(verification.getSpecialty())
                .evidenceHospitalName(verification.getHospitalName())
                .credentialValidUntil(verification.getCredentialValidUntil())
                .credentialNoExpiryConfirmed(false)
                .build();
        when(verificationRepository.findByUserId(doctor.getId())).thenReturn(Optional.of(verification));
        when(auditRepository.findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(verification.getId()))
                .thenReturn(Optional.of(approval));

        assertTrue(policy.isEligibleDoctor(doctor));
    }
}
