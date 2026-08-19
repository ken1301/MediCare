DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'booking_requests'
    ) THEN
        -- 1. Cancel linked SCHEDULED appointments for loser duplicates
        WITH ranked_bookings AS (
            SELECT
                id,
                appointment_id,
                ROW_NUMBER() OVER (
                    PARTITION BY patient_id, doctor_id
                    ORDER BY
                        CASE status
                            WHEN 'ACTIVE' THEN 1
                            WHEN 'RESTRICTED' THEN 2
                            WHEN 'APPROVED' THEN 3
                            WHEN 'PENDING' THEN 4
                            ELSE 5
                        END ASC,
                        updated_at DESC,
                        created_at DESC,
                        id DESC
                ) AS rn
            FROM booking_requests
            WHERE request_type = 'ONLINE_CHAT'
              AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED')
        )
        UPDATE appointments a
        SET status = 'CANCELLED'
        FROM ranked_bookings rb
        WHERE rb.rn > 1
          AND rb.appointment_id = a.id
          AND a.status = 'SCHEDULED';

        -- 2. Mark loser duplicate booking requests CANCELLED with deterministic cancellation reason
        WITH ranked_bookings AS (
            SELECT
                id,
                ROW_NUMBER() OVER (
                    PARTITION BY patient_id, doctor_id
                    ORDER BY
                        CASE status
                            WHEN 'ACTIVE' THEN 1
                            WHEN 'RESTRICTED' THEN 2
                            WHEN 'APPROVED' THEN 3
                            WHEN 'PENDING' THEN 4
                            ELSE 5
                        END ASC,
                        updated_at DESC,
                        created_at DESC,
                        id DESC
                ) AS rn
            FROM booking_requests
            WHERE request_type = 'ONLINE_CHAT'
              AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED')
        )
        UPDATE booking_requests br
        SET status = 'CANCELLED',
            cancellation_reason = COALESCE(br.cancellation_reason, 'Cancelled due to duplicate active consultation resolution')
        FROM ranked_bookings rb
        WHERE rb.rn > 1
          AND rb.id = br.id;

        -- 3. Create partial unique index if not exists
        IF NOT EXISTS (
            SELECT 1
            FROM pg_indexes
            WHERE schemaname = current_schema()
              AND indexname = 'ux_booking_requests_single_active_online_consultation'
        ) THEN
            CREATE UNIQUE INDEX ux_booking_requests_single_active_online_consultation
                ON booking_requests (patient_id, doctor_id)
                WHERE request_type = 'ONLINE_CHAT'
                  AND status IN ('PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED');
        END IF;
    END IF;
END $$;
