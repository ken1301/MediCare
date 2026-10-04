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

export function getAppointments(accessToken: string, profileId: number) {
  return requestJson<PageResponse<Appointment>>(
    `/health-profiles/${profileId}/appointments/v2?page=0&size=50`,
    { accessToken },
  );
}

export function createAppointment(
  accessToken: string,
  body: AppointmentCreateRequest,
) {
  return requestJson<Appointment>('/appointments', {
    method: 'POST',
    accessToken,
    body,
  });
}

export function cancelAppointment(accessToken: string, appointmentId: number) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/cancel`, {
    method: 'PUT',
    accessToken,
  });
}

export function completeAppointment(
  accessToken: string,
  appointmentId: number,
) {
  return requestJson<Appointment>(`/appointments/${appointmentId}/complete`, {
    method: 'PUT',
    accessToken,
  });
}
