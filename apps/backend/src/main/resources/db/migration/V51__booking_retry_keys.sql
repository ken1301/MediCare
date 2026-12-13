-- Older clients omit the key. PostgreSQL permits multiple NULL values.
ALTER TABLE booking_requests
    ADD COLUMN client_request_id VARCHAR(80),
    ADD COLUMN requested_family_id BIGINT;
CREATE UNIQUE INDEX uq_booking_patient_retry
    ON booking_requests (patient_id, client_request_id)
    WHERE client_request_id IS NOT NULL;
