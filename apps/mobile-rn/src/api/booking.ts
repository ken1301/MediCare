import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type DoctorSummary = {
  id: number;
  email: string;
  fullName: string;
  avatarUrl?: string;
  certificationNumber?: string;
  specialty?: string;
  hospitalName?: string;
  documentUrl?: string;
  approvedAt?: string;
};

export type DoctorPublicProfile = {
  id: number;
  fullName: string;
  avatarUrl?: string;
  specialty?: string;
  hospitalName?: string;
  certificationNumber?: string;
  isVerified: boolean;
  verifiedAt?: string;
};

export async function getDoctorPublicProfile(
  accessToken: string,
  doctorId: number,
): Promise<DoctorPublicProfile> {
  const profile = await requestJson<
    Omit<DoctorPublicProfile, 'isVerified'> & {
      verified?: boolean;
      isVerified?: boolean;
    }
  >(`/doctors/${doctorId}/profile`, { accessToken });
  return {
    ...profile,
    isVerified: profile.verified ?? profile.isVerified ?? false,
  };
}

export type BookingStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'ACTIVE'
  | 'COMPLETED'
  | 'RESTRICTED'
  | string;
export type BookingRequestType = 'ONLINE_CHAT' | 'OFFLINE_CLINIC';

export type Booking = {
  id: number;
  patientId: number;
  patientFullName: string;
  contactFullName?: string | null;
  patientAvatarUrl?: string;
  doctorId: number;
  doctorFullName?: string;
  doctorAvatarUrl?: string;
  doctorSpecialty?: string;
  doctorHospitalName?: string;
  healthProfileId?: number;
  healthProfileName?: string;
  familyName?: string;
  requestType: BookingRequestType;
  status: BookingStatus;
  note: string;
  preferredTimeNote?: string;
  queueNumber?: number;
  rescheduleRequestedAt?: string;
  rescheduleDeclineReason?: string;
  rejectReason?: string;
  scheduledAt?: string;
  confirmedLocation?: string;
  confirmedNote?: string;
  cancellationReason?: string;
  appointmentId?: number;
  appointmentStatus?: string;
  createdAt?: string;
  updatedAt?: string;
};

export type ConsultationInboxItem = {
  id: number;
  latestBookingId: number;
  patientId: number;
  patientFullName: string;
  doctorId: number;
  doctorFullName: string;
  status: BookingStatus;
};

export function getConsultationInbox(accessToken: string, page = 0) {
  return requestJson<PageResponse<ConsultationInboxItem>>(
    `/bookings/consultation-inbox/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export type CreateBookingRequest = {
  clientRequestId?: string;
  doctorId: number;
  healthProfileId: number;
  familyId?: number;
  requestType: BookingRequestType;
  note: string;
  preferredTimeNote?: string;
  preferredAt?: string;
};

export type BookingCapacity = {
  morningRemaining: number;
  afternoonRemaining: number;
  capacityPerShift: number;
};

export function getBookingCapacity(
  accessToken: string,
  doctorId: number,
  date: string,
) {
  return requestJson<BookingCapacity>(
    `/bookings/doctors/${doctorId}/capacity?date=${encodeURIComponent(date)}`,
    { accessToken },
  );
}

export function getDoctors(accessToken: string, page = 0) {
  return requestJson<PageResponse<DoctorSummary>>(
    `/bookings/doctors/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export function getPatientBookings(accessToken: string, page = 0) {
  return requestJson<PageResponse<Booking>>(
    `/bookings/patient/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export function getDoctorBookings(accessToken: string, page = 0) {
  return requestJson<PageResponse<Booking>>(
    `/bookings/doctor/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export function createBooking(accessToken: string, body: CreateBookingRequest) {
  return requestJson<Booking>('/bookings', {
    method: 'POST',
    accessToken,
    body,
    familyId: body.familyId,
  });
}

export function cancelBooking(
  accessToken: string,
  bookingId: number,
  cancellationReason?: string,
) {
  return requestJson<Booking>(`/bookings/${bookingId}/cancel`, {
    method: 'POST',
    accessToken,
    body: cancellationReason ? { cancellationReason } : {},
  });
}

export function approveBooking(accessToken: string, bookingId: number) {
  return requestJson<Booking>(`/bookings/${bookingId}/approve`, {
    method: 'POST',
    accessToken,
  });
}

export function rejectBooking(
  accessToken: string,
  bookingId: number,
  rejectionReason: string,
) {
  return requestJson<Booking>(`/bookings/${bookingId}/reject`, {
    method: 'POST',
    accessToken,
    body: { rejectionReason },
  });
}

export function confirmBookingSchedule(
  accessToken: string,
  bookingId: number,
  body: {
    scheduledAt: string;
    confirmedLocation?: string;
    confirmedNote?: string;
  },
) {
  return requestJson<Booking>(`/bookings/${bookingId}/confirm-schedule`, {
    method: 'POST',
    accessToken,
    body,
  });
}

export function requestBookingReschedule(
  accessToken: string,
  bookingId: number,
  scheduledAt: string,
) {
  return requestJson<Booking>(`/bookings/${bookingId}/reschedule-request`, {
    method: 'POST',
    accessToken,
    body: { scheduledAt },
  });
}

export function declineBookingReschedule(
  accessToken: string,
  bookingId: number,
  reason: string,
) {
  return requestJson<Booking>(`/bookings/${bookingId}/reschedule-decline`, {
    method: 'POST',
    accessToken,
    body: { reason },
  });
}

export function completeBooking(accessToken: string, bookingId: number) {
  return requestJson<Booking>(`/bookings/${bookingId}/complete`, {
    method: 'POST',
    accessToken,
  });
}

export function restrictBooking(accessToken: string, bookingId: number) {
  return requestJson<Booking>(`/bookings/${bookingId}/restrict`, {
    method: 'POST',
    accessToken,
  });
}

export function unrestrictBooking(accessToken: string, bookingId: number) {
  return requestJson<Booking>(`/bookings/${bookingId}/unrestrict`, {
    method: 'POST',
    accessToken,
  });
}
