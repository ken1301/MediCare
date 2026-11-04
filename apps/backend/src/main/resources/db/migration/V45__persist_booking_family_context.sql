ALTER TABLE booking_requests
    ADD COLUMN family_name VARCHAR(100);

-- Preserve the direct family attached to dependent health profiles.
UPDATE booking_requests booking
SET family_name = family.name
FROM health_profiles profile
JOIN families family ON family.id = profile.family_id
WHERE booking.health_profile_id = profile.id
  AND booking.family_name IS NULL;

-- For older self-profile bookings, backfill only when the patient belonged to
-- exactly one family. Multi-family history has no reliable selected-family
-- record, so it intentionally remains unknown instead of guessing.
UPDATE booking_requests booking
SET family_name = family.name
FROM health_profiles profile
JOIN family_members membership ON membership.user_id = profile.user_id
JOIN families family ON family.id = membership.family_id
WHERE booking.health_profile_id = profile.id
  AND booking.family_name IS NULL
  AND profile.family_id IS NULL
  AND profile.user_id = booking.patient_id
  AND (
      SELECT COUNT(*)
      FROM family_members other_membership
      WHERE other_membership.user_id = profile.user_id
  ) = 1;
