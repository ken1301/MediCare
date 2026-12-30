import { requestReminderSync } from '../notifications/reminderSyncSignal';
import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type Medication = {
  id: number;
  healthProfileId: number;
  medicineName: string;
  dosage?: string;
  doseQuantity?: number;
  doseUnit?: MedicineUnit;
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

export function getMedications(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
  page = 0,
) {
  return requestJson<PageResponse<Medication>>(
    `/health-profiles/${profileId}/medications?page=${page}&size=30`,
    { accessToken, familyId },
  );
}

export function getMedicationLog(
  accessToken: string,
  profileId: number,
  logId: number,
  familyId?: number | null,
) {
  return requestJson<MedicationLog & { healthProfileId: number }>(
    `/health-profiles/${profileId}/medication-logs/${logId}`,
    { accessToken, familyId },
  );
}

export function getTodayMedicationLogs(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
) {
  return requestJson<MedicationLog[]>(
    `/medications/today?profileId=${profileId}`,
    { accessToken, familyId },
  );
}

export function createMedication(
  accessToken: string,
  profileId: number,
  body: MedicationCreateRequest,
  familyId?: number | null,
  idempotencyKey?: string,
) {
  return requestJson<Medication>(`/health-profiles/${profileId}/medications`, {
    method: 'POST',
    accessToken,
    body,
    idempotencyKey,
    familyId,
  }).then(afterScheduleChange);
}

export function updateMedication(
  accessToken: string,
  medicationId: number,
  body: MedicationUpdateRequest,
  familyId?: number | null,
) {
  return requestJson<Medication>(`/medications/${medicationId}`, {
    method: 'PUT',
    accessToken,
    body,
    familyId,
  }).then(afterScheduleChange);
}

export function checkInMedication(
  accessToken: string,
  logId: number,
  /** PENDING takes a mark back and returns any cabinet stock it used. */
  status: 'TAKEN' | 'SKIPPED' | 'PENDING',
  familyId?: number | null,
) {
  return requestJson<void>(`/medication-logs/${logId}/check-in`, {
    method: 'POST',
    accessToken,
    body: { status },
    familyId,
  }).then(afterScheduleChange);
}

export function completeMedication(
  accessToken: string,
  medicationId: number,
  familyId?: number | null,
) {
  return requestJson<void>(`/medications/${medicationId}/complete`, {
    method: 'PUT',
    accessToken,
    familyId,
  }).then(afterScheduleChange);
}

export function deleteMedication(
  accessToken: string,
  medicationId: number,
  familyId?: number | null,
) {
  return requestJson<void>(`/medications/${medicationId}`, {
    method: 'DELETE',
    accessToken,
    familyId,
  }).then(afterScheduleChange);
}

/** A saved change to a schedule or a dose moves the local reminders too. */
function afterScheduleChange<T>(result: T): T {
  requestReminderSync();
  return result;
}
