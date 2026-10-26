package com.medicare.backend.features.doctorverification.entity;

import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "doctor_verification_audit_logs")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DoctorVerificationAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "doctor_verification_id", nullable = false, updatable = false)
    private Long doctorVerificationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private DoctorVerificationDecision decision;

    @Column(name = "reviewer_user_id", updatable = false)
    private Long reviewerUserId;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    @Column(name = "review_method", nullable = false, length = 40, updatable = false)
    private String reviewMethod;

    @Column(name = "evidence_document_url", length = 1000, updatable = false)
    private String evidenceDocumentUrl;

    @Column(name = "evidence_certification_number", length = 100, updatable = false)
    private String evidenceCertificationNumber;

    @Column(name = "evidence_specialty", length = 100, updatable = false)
    private String evidenceSpecialty;

    @Column(name = "evidence_hospital_name", length = 200, updatable = false)
    private String evidenceHospitalName;

    @Column(name = "verified_scope", columnDefinition = "TEXT", updatable = false)
    private String verifiedScope;

    @Column(name = "review_notes", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String reviewNotes;

    @Column(name = "credential_valid_until", updatable = false)
    private LocalDate credentialValidUntil;

    @Column(name = "credential_no_expiry_confirmed", nullable = false, updatable = false)
    private boolean credentialNoExpiryConfirmed;

    @Column(name = "credential_no_expiry_reason", length = 1000, updatable = false)
    private String credentialNoExpiryReason;
}
