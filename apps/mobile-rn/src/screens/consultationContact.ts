import type { Booking } from '../api/booking';

export function getConsultationContactName(booking: Booking) {
  const contactName = booking.contactFullName?.trim();
  if (contactName) return contactName;

  const hasCareProfile =
    booking.healthProfileId != null ||
    Boolean(booking.healthProfileName?.trim());
  if (hasCareProfile) return 'Chưa ghi nhận người liên hệ';

  return booking.patientFullName?.trim() || 'Chưa ghi nhận người liên hệ';
}
