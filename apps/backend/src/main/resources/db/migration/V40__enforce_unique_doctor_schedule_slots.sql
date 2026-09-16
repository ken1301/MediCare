-- Keep one active booking per doctor and exact scheduled slot.
-- Resolve legacy duplicates deterministically without deleting appointments or
-- other clinical history before creating the database invariant.
DO $$
BEGIN
    IF to_regclass('public.booking_requests') IS NOT NULL THEN
        WITH ranked_bookings AS (
            SELECT
                br.id,
                br.appointment_id,
                ROW_NUMBER() OVER (
                    PARTITION BY br.doctor_id, br.scheduled_at
                    ORDER BY
                        CASE br.status
                            WHEN 'ACTIVE' THEN 1
                            WHEN 'RESTRICTED' THEN 2
                            WHEN 'APPROVED' THEN 3
                            ELSE 4
                        END ASC,
                        CASE
                            WHEN a.status = 'SCHEDULED' THEN 1
                            ELSE 2
                        END ASC,
                        br.updated_at DESC,
                        br.created_at DESC,
                        br.id DESC
                ) AS rn
            FROM booking_requests br
            LEFT JOIN appointments a ON a.id = br.appointment_id
            WHERE br.scheduled_at IS NOT NULL
              AND br.status IN ('APPROVED', 'ACTIVE', 'RESTRICTED')
        )
        UPDATE appointments a
        SET status = 'CANCELLED',
            updated_at = NOW()
        FROM ranked_bookings rb
        WHERE rb.rn > 1
          AND rb.appointment_id = a.id
          AND a.status = 'SCHEDULED';

        WITH ranked_bookings AS (
            SELECT
                br.id,
                ROW_NUMBER() OVER (
                    PARTITION BY br.doctor_id, br.scheduled_at
                    ORDER BY
                        CASE br.status
                            WHEN 'ACTIVE' THEN 1
                            WHEN 'RESTRICTED' THEN 2
                            WHEN 'APPROVED' THEN 3
                            ELSE 4
                        END ASC,
                        CASE
                            WHEN EXISTS (
                                SELECT 1
                                FROM appointments a
                                WHERE a.id = br.appointment_id
                                  AND a.status = 'SCHEDULED'
                            ) THEN 1
                            ELSE 2
                        END ASC,
                        br.updated_at DESC,
                        br.created_at DESC,
                        br.id DESC
                ) AS rn
            FROM booking_requests br
            WHERE br.scheduled_at IS NOT NULL
              AND br.status IN ('APPROVED', 'ACTIVE', 'RESTRICTED')
        )
        UPDATE booking_requests br
        SET status = 'CANCELLED',
            cancellation_reason = COALESCE(
                br.cancellation_reason,
                'Cancelled due to duplicate doctor schedule slot resolution'
            ),
            updated_at = NOW()
        FROM ranked_bookings rb
        WHERE rb.rn > 1
          AND rb.id = br.id;
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_booking_requests_doctor_schedule_slot
    ON booking_requests (doctor_id, scheduled_at)
    WHERE scheduled_at IS NOT NULL
      AND status IN ('APPROVED', 'ACTIVE', 'RESTRICTED');
