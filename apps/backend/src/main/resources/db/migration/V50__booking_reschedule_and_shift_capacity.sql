ALTER TABLE booking_requests
    ADD COLUMN IF NOT EXISTS preferred_at timestamptz,
    ADD COLUMN IF NOT EXISTS reschedule_requested_at timestamptz,
    ADD COLUMN IF NOT EXISTS reschedule_decline_reason varchar(2000),
    ADD COLUMN IF NOT EXISTS queue_number integer,
    ADD COLUMN IF NOT EXISTS queue_date date,
    ADD COLUMN IF NOT EXISTS queue_shift varchar(10);

-- Existing confirmed clinic bookings receive stable numbers in Vietnam local
-- date/shift order. No booking, appointment, or clinical row is removed.
WITH ranked_confirmed_clinic_bookings AS (
    SELECT
        booking.id,
        (booking.scheduled_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS local_date,
        CASE
            WHEN (booking.scheduled_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time < TIME '12:00'
                THEN 'MORNING'
            ELSE 'AFTERNOON'
        END AS local_shift,
        ROW_NUMBER() OVER (
            PARTITION BY booking.doctor_id,
                (booking.scheduled_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date,
                CASE
                    WHEN (booking.scheduled_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time < TIME '12:00'
                        THEN 'MORNING'
                    ELSE 'AFTERNOON'
                END
            ORDER BY booking.scheduled_at, booking.created_at, booking.id
        ) AS assigned_queue_number
    FROM booking_requests booking
    WHERE booking.request_type = 'OFFLINE_CLINIC'
      AND booking.scheduled_at IS NOT NULL
      AND booking.status IN ('APPROVED', 'ACTIVE', 'RESTRICTED', 'COMPLETED')
)
UPDATE booking_requests booking
SET queue_number = ranked.assigned_queue_number::integer,
    queue_date = ranked.local_date,
    queue_shift = ranked.local_shift
FROM ranked_confirmed_clinic_bookings ranked
WHERE ranked.id = booking.id;

ALTER TABLE booking_requests
    ADD CONSTRAINT chk_booking_requests_queue_assignment
        CHECK (
            (queue_number IS NULL AND queue_date IS NULL AND queue_shift IS NULL)
            OR (
                queue_number IS NOT NULL
                AND queue_number > 0
                AND queue_date IS NOT NULL
                AND queue_shift IS NOT NULL
                AND queue_shift IN ('MORNING', 'AFTERNOON')
            )
        );

CREATE UNIQUE INDEX ux_booking_requests_doctor_shift_queue_number
    ON booking_requests (doctor_id, queue_date, queue_shift, queue_number)
    WHERE queue_number IS NOT NULL
      AND status IN ('APPROVED', 'ACTIVE', 'RESTRICTED', 'COMPLETED');

CREATE INDEX idx_booking_requests_doctor_capacity
    ON booking_requests (doctor_id, request_type, scheduled_at, status);
