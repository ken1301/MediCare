import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type VaccinationDoseStatus = 'PENDING' | 'COMPLETED' | 'MISSED';

export type VaccinationDose = {
  id: number;
  doseNumber: number;
  scheduledDate?: string;
  dateAdministered?: string;
  location?: string;
  administeredBy?: string;
  status: VaccinationDoseStatus;
  notes?: string;
};

export type VaccinationRecord = {
  id: number;
  healthProfileId: number;
  vaccineName: string;
  totalDoses?: number;
  doseIntervalDays?: number;
  notes?: string;
  doses: VaccinationDose[];
};

export type CreateVaccinationRequest = {
  vaccineName: string;
  doseNumber: number;
  status: VaccinationDoseStatus;
  date: string;
  location?: string;
  doseIntervalDays?: number;
  notes?: string;
};

export type UpdateScheduledDoseRequest = {
  scheduledDate: string;
  location?: string;
  notes?: string;
};

export type AdministerDoseRequest = {
  dateAdministered: string;
  location?: string;
  administeredBy?: string;
  notes?: string;
};

export function getVaccinations(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
  page = 0,
) {
  return requestJson<PageResponse<VaccinationRecord>>(
    `/health-profiles/${profileId}/vaccinations/v2?page=${page}&size=50`,
    { accessToken, familyId },
  );
}

export function createVaccination(
  accessToken: string,
  profileId: number,
  body: CreateVaccinationRequest,
  familyId?: number | null,
) {
  return requestJson<VaccinationRecord>(
    `/health-profiles/${profileId}/vaccinations`,
    { method: 'POST', accessToken, body, familyId },
  );
}

export function updateScheduledDose(
  accessToken: string,
  doseId: number,
  body: UpdateScheduledDoseRequest,
  familyId?: number | null,
) {
  return requestJson<VaccinationRecord>(`/vaccination-doses/${doseId}`, {
    method: 'PUT',
    accessToken,
    body,
    familyId,
  });
}

export function administerDose(
  accessToken: string,
  doseId: number,
  body: AdministerDoseRequest,
  familyId?: number | null,
) {
  return requestJson<VaccinationRecord>(
    `/vaccination-doses/${doseId}/administer`,
    { method: 'PUT', accessToken, body, familyId },
  );
}
