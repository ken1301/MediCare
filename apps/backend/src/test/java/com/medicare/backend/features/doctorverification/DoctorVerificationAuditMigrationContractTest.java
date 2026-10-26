package com.medicare.backend.features.doctorverification;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DoctorVerificationAuditMigrationContractTest {

    @Test
    void migrationPersistsReviewEvidenceAndPreventsAuditMutation() throws IOException {
        String migration;
        try (var input = new ClassPathResource("db/migration/V43__add_doctor_verification_decision_audit.sql")
                .getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(migration.contains("reviewer_user_id bigint,"));
        assertTrue(migration.contains("decided_at timestamptz NOT NULL"));
        assertTrue(migration.contains("review_method = 'UPLOADED_DOCUMENTS'"));
        assertTrue(migration.contains("decision IN ('APPROVED', 'REJECTED', 'REVOKED', 'EXPIRED')"));
        assertTrue(migration.contains("review_method IN ('UPLOADED_DOCUMENTS', 'ADMIN_ACTION', 'SYSTEM_EXPIRY')"));
        assertTrue(migration.contains("decision = 'REVOKED' AND review_method = 'ADMIN_ACTION'"));
        assertTrue(migration.contains("evidence_document_url varchar(1000)"));
        assertTrue(migration.contains("verified_scope text"));
        assertTrue(migration.contains("review_notes text NOT NULL"));
        assertTrue(migration.contains("credential_valid_until date"));
        assertTrue(migration.contains("credential_no_expiry_confirmed boolean NOT NULL DEFAULT false"));
        assertTrue(migration.contains("credential_no_expiry_reason varchar(1000)"));
        assertTrue(migration.contains("decision = 'EXPIRED' AND reviewer_user_id IS NULL"));
        assertTrue(migration.contains("ADD COLUMN credential_valid_until date"));
        assertTrue(migration.contains("ADD COLUMN credential_no_expiry_confirmed boolean NOT NULL DEFAULT false"));
        assertTrue(migration.contains("DROP CONSTRAINT doctor_verifications_status_check"));
        assertTrue(migration.contains("CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED'))"));
        assertTrue(migration.contains("BEFORE UPDATE OR DELETE OR TRUNCATE"));
        assertTrue(migration.contains("SET role = 'USER'"),
                "Legacy doctors without a qualifying decision must lose doctor access");
        assertTrue(migration.contains("SET status = 'PENDING'"),
                "Legacy records without a qualifying decision must become reviewable pending requests");
        assertTrue(migration.contains("JOIN booking_requests booking ON booking.doctor_id = u.id"),
                "V43 must identify open bookings for legacy approvals that will be locked");
        assertTrue(migration.contains("V43 cannot lock legacy doctor approvals while open bookings remain"),
                "V43 must stop before stranding existing patient bookings");
        assertTrue(migration.contains("Resolve each listed appointment or consultation and notify the patient"));
        assertTrue(migration.contains("decision = 'APPROVED'"));
        assertTrue(migration.contains("review_method = 'UPLOADED_DOCUMENTS'"));
        assertFalse(migration.matches("(?is).*INSERT\\s+INTO\\s+doctor_verification_audit_logs.*"),
                "V43 must not fabricate historical reviewer or evidence audits");
    }
}
