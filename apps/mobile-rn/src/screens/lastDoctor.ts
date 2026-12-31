import type { Booking } from '../api/booking';

const seenStatuses = ['APPROVED', 'ACTIVE', 'RESTRICTED', 'COMPLETED'];

/**
 * The doctor who most recently took a request for exactly this health profile.
 * Declined, cancelled and unanswered requests do not count.
 */
export function lastDoctorId(
  bookings: Booking[],
  profileId?: number | null,
): number | undefined {
  if (!profileId) return undefined;
  return bookings
    .filter(
      booking =>
        booking.healthProfileId === profileId &&
        seenStatuses.includes(booking.status),
    )
    .sort((a, b) => (b.createdAt ?? '').localeCompare(a.createdAt ?? ''))[0]
    ?.doctorId;
}
