package com.medicare.backend.features.doctorverification.dto.response;

import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DoctorVerificationReviewAuditResponse {

    private DoctorVerificationDecision decision;
    private Long reviewerUserId;
    private Instant decidedAt;
    private String reviewMethod;
    private String evidenceDocumentUrl;
    private String evidenceCertificationNumber;
    private String evidenceSpecialty;
    private String evidenceHospitalName;
    private String verifiedScope;
    private String reviewNotes;
    private LocalDate credentialValidUntil;
    private boolean credentialNoExpiryConfirmed;
    private String credentialNoExpiryReason;
}
