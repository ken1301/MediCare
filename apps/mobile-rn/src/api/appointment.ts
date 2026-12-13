import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type AppointmentStatus =
  | 'SCHEDULED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'PENDING'
  | string;

export type Appointment = {
  id: number;
  bookingId?: number | null;
  healthProfileId: number;
  doctorName?: string;
  hospitalName?: string;
  address?: string;
  appointmentDate: string;
  status: AppointmentStatus;
  notes?: string;
  resultNotes?: string;
  createdAt?: string;
  updatedAt?: string;
};

export type AppointmentCreateRequest = {
  healthProfileId: number;
  hospitalName?: string;
  doctorName?: string;
  appointmentDate: string;
  address?: string;
  notes?: string;
};

export type AppointmentUpdateRequest = Partial<
  Omit<AppointmentCreateRequest, 'healthProfileId'>
>;

export function getAppointments(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
  page = 0,
) {
  return requestJson<PageResponse<Appointment>>(
    `/health-profiles/${profileId}/appointments/v2?page=${page}&size=50`,
    { accessToken, familyId },
  );
}

export function createAppointment(
  accessToken: string,
  body: AppointmentCreateRequest,
  familyId?: number | null,
) {
  return requestJson<Appointment>('/appointments', {
    method: 'POST',
    accessToken,
    body,
    familyId,
  });
}

export function updateAppointment(
  accessToken: string,
  appointmentId: number,
  body: AppointmentUpdateRequest,
  familyId?: number | null,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}`, {
    method: 'PUT',
    accessToken,
    body,
    familyId,
  });
}

export function assignAppointmentMember(
  accessToken: string,
  appointmentId: number,
  healthProfileId: number,
  familyId?: number | null,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/members`, {
    method: 'POST',
    accessToken,
    body: { healthProfileId },
    familyId,
  });
}

export function updateAppointmentResultNotes(
  accessToken: string,
  appointmentId: number,
  resultNotes: string,
  familyId?: number | null,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/notes`, {
    method: 'PUT',
    accessToken,
    body: { resultNotes },
    familyId,
  });
}

export function cancelAppointment(
  accessToken: string,
  appointmentId: number,
  familyId?: number | null,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/cancel`, {
    method: 'PUT',
    accessToken,
    familyId,
  });
}

export function completeAppointment(
  accessToken: string,
  appointmentId: number,
  familyId?: number | null,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/complete`, {
    method: 'PUT',
    accessToken,
    familyId,
  });
}
