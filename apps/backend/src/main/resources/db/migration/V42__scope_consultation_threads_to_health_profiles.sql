DO $$
DECLARE
    ambiguous_threads text;
BEGIN
    SELECT string_agg(
               format(
                   'thread_id=%s, profile_ids=%s, booking_count=%s, null_profile_bookings=%s',
                   thread_id,
                   coalesce(array_to_string(profile_ids, ','), 'none'),
                   booking_count,
                   null_profile_bookings
               ),
               '; ' ORDER BY thread_id
           )
      INTO ambiguous_threads
      FROM (
          SELECT thread.id AS thread_id,
                 array_agg(DISTINCT booking.health_profile_id ORDER BY booking.health_profile_id)
                     FILTER (WHERE booking.health_profile_id IS NOT NULL) AS profile_ids,
                 count(booking.id) AS booking_count,
                 count(*) FILTER (
                     WHERE booking.id IS NOT NULL AND booking.health_profile_id IS NULL
                 ) AS null_profile_bookings
            FROM consultation_threads thread
            LEFT JOIN booking_requests booking
              ON booking.consultation_thread_id = thread.id
           GROUP BY thread.id
          HAVING count(booking.id) = 0
              OR count(DISTINCT booking.health_profile_id) <> 1
              OR bool_or(booking.id IS NOT NULL AND booking.health_profile_id IS NULL)
      ) ambiguous;

    IF ambiguous_threads IS NOT NULL THEN
        RAISE EXCEPTION
            'Cannot safely backfill consultation thread health profiles; orphaned or ambiguous booking ownership found: %',
            ambiguous_threads
            USING HINT = 'Resolve the listed threads so each thread has exactly one linked booking profile, then rerun this migration.';
    END IF;
END $$;

ALTER TABLE consultation_threads
    ADD COLUMN health_profile_id bigint;

UPDATE consultation_threads thread
   SET health_profile_id = grouped.profile_id
  FROM (
      SELECT consultation_thread_id,
             min(health_profile_id) AS profile_id
        FROM booking_requests
       WHERE consultation_thread_id IS NOT NULL
       GROUP BY consultation_thread_id
      HAVING count(DISTINCT health_profile_id) = 1
         AND count(*) FILTER (WHERE health_profile_id IS NULL) = 0
  ) grouped
 WHERE thread.id = grouped.consultation_thread_id;

ALTER TABLE consultation_threads
    ADD CONSTRAINT fk_consultation_threads_health_profile
    FOREIGN KEY (health_profile_id) REFERENCES health_profiles (id);

ALTER TABLE consultation_threads
    ALTER COLUMN health_profile_id SET NOT NULL;

ALTER TABLE consultation_threads
    DROP CONSTRAINT IF EXISTS idx_consultation_thread_pair;

DROP INDEX IF EXISTS idx_consultation_thread_pair;

CREATE UNIQUE INDEX idx_consultation_thread_profile_pair
    ON consultation_threads (patient_id, doctor_id, health_profile_id);
