import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type Medication = {
  id: number;
  healthProfileId: number;
  medicineName: string;
  dosage?: string;
  doseQuantity?: number;
  doseUnit?: string;
  frequency?: string;
  timesPerDay?: number;
  timeSlots?: string[];
  startDate?: string;
  endDate?: string;
  status?: string;
  notes?: string;
};

export type MedicationLog = {
  id: number;
  medicationId: number;
  medicineName: string;
  dosage?: string;
  scheduledTime: string;
  takenTime?: string;
  status: string;
  notes?: string;
};

export type MedicationFrequency =
  | 'ONCE_DAILY'
  | 'TWICE_DAILY'
  | 'THREE_TIMES_DAILY'
  | 'WEEKLY'
  | 'DAILY'
  | 'EVERY_OTHER_DAY'
  | 'SPECIFIC_DAYS'
  | 'AS_NEEDED'
  | 'CUSTOM';

export type MedicineUnit =
  | 'TABLET'
  | 'CAPSULE'
  | 'ML'
  | 'MG'
  | 'G'
  | 'DROP'
  | 'PUFF'
  | 'SACHET'
  | 'PIECE'
  | 'VIAL'
  | 'AMPOULE'
  | 'TUBE'
  | 'SPRAY'
  | 'PATCH'
  | 'BOTTLE'
  | 'DOSE'
  | 'OTHER';

export type MedicationCreateRequest = {
  medicineName: string;
  dosage?: string;
  doseQuantity?: number;
  doseUnit?: MedicineUnit;
  frequency: MedicationFrequency;
  timesPerDay?: number;
  timeSlots?: string[];
  startDate: string;
  endDate?: string;
  notes?: string;
};

export type MedicationUpdateRequest = Partial<MedicationCreateRequest>;

export function getMedications(accessToken: string, profileId: number) {
  return requestJson<PageResponse<Medication>>(
    `/health-profiles/${profileId}/medications?page=0&size=30`,
    { accessToken },
  );
}

export function getTodayMedicationLogs(accessToken: string, profileId: number) {
  return requestJson<MedicationLog[]>(
    `/medications/today?profileId=${profileId}`,
    { accessToken },
  );
}

export function createMedication(
  accessToken: string,
  profileId: number,
  body: MedicationCreateRequest,
) {
  return requestJson<Medication>(`/health-profiles/${profileId}/medications`, {
    method: 'POST',
    accessToken,
    body,
  });
}

export function updateMedication(
  accessToken: string,
  medicationId: number,
  body: MedicationUpdateRequest,
) {
  return requestJson<Medication>(`/medications/${medicationId}`, {
    method: 'PUT',
    accessToken,
    body,
  });
}

export function checkInMedication(
  accessToken: string,
  logId: number,
  status: 'TAKEN' | 'SKIPPED',
) {
  return requestJson<void>(`/medication-logs/${logId}/check-in`, {
    method: 'POST',
    accessToken,
    body: { status },
  });
}
