package com.medicare.backend.features.doctorverification.dto.response;

import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
@Builder
public class DoctorVerificationResponse {

    private Long id;
    private Long userId;
    private String userEmail;
    private String userFullName;
    private String certificationNumber;
    private String specialty;
    private String hospitalName;
    private String documentUrl;
    private VerificationStatus status;
    private String rejectionReason;
    private LocalDate credentialValidUntil;
    private boolean credentialNoExpiryConfirmed;
    private DoctorVerificationReviewAuditResponse latestAudit;
    private Instant createdAt;
    private Instant updatedAt;
}
