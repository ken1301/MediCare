-- The booking service allows one active online consultation per patient,
-- doctor, and health profile. Replace V22's broader patient/doctor index so
-- family members can each have a consultation with the same doctor.
DROP INDEX IF EXISTS ux_booking_requests_single_active_online_consultation;

CREATE UNIQUE INDEX ux_booking_requests_single_active_online_consultation
    ON booking_requests (patient_id, doctor_id, health_profile_id)
    WHERE request_type = 'ONLINE_CHAT'
      AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED');

-- Keep the previous patient/doctor uniqueness guarantee for legacy active
-- requests that have no profile. New API requests require a profile, but the
-- nullable legacy column must not let duplicate active rows bypass uniqueness.
CREATE UNIQUE INDEX ux_booking_requests_active_online_null_profile
    ON booking_requests (patient_id, doctor_id)
    WHERE request_type = 'ONLINE_CHAT'
      AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED')
      AND health_profile_id IS NULL;
