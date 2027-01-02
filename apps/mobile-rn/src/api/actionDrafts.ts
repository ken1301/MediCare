import { requestReminderSync } from '../notifications/reminderSyncSignal';
import type { BookingRequestType } from './booking';
import type { DrugAllergyStatus } from './drugAllergies';
import { requestJson } from './http';
import type { MedicationCreateRequest } from './medication';

/** Saving a long prescription creates many reminders; a retry is harmless. */
const CONFIRM_TIMEOUT_MS = 20_000;

export type CheckFinding = {
  code:
    | 'ALLERGY_MATCH'
    | 'DUPLICATE_ACTIVE'
    | 'DUPLICATE_IN_PRESCRIPTION'
    | 'UNKNOWN_MEDICINE';
  ingredient?: string | null;
  allergyLabel?: string | null;
  otherMedicines: string[];
};

export type PrescriptionCheckResult = {
  items: { index: number; medicineName: string; findings: CheckFinding[] }[];
  allergyStatus: DrugAllergyStatus;
  allergyNote?: string | null;
  uncheckedActiveMedicines: string[];
  checkHash: string;
};

/** What the care agent chose; an online chat has no date and no shift. */
export type BookingSuggestion = {
  doctorId: number;
  requestType: BookingRequestType;
  date?: string | null;
  shift?: 'MORNING' | 'AFTERNOON' | null;
};

export type FollowUpDates = {
  prescriptionDate?: string | null;
  suggestedDate?: string | null;
  suggestion?: BookingSuggestion | null;
};

export type ActionDraft = {
  id: number;
  type: 'MEDICATION_BATCH' | 'FOLLOW_UP_BOOKING';
  status: 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';
  profileId: number;
  expiresAt: string;
  medications?: MedicationCreateRequest[] | null;
  followUp?: FollowUpDates | null;
  /** Worked out again on every read; only for a pending medicine draft. */
  check?: PrescriptionCheckResult | null;
  resultIds: number[];
};

export type CreateActionDraftRequest =
  | {
      type: 'MEDICATION_BATCH';
      replacesDraftId?: number;
      medications: MedicationCreateRequest[];
    }
  | { type: 'FOLLOW_UP_BOOKING'; followUp: FollowUpDates };

export type ConfirmActionDraftRequest = {
  acceptedCheckHash?: string;
  acknowledgedAllergyItems?: number[];
  booking?: {
    doctorId: number;
    requestType: BookingRequestType;
    preferredAt?: string;
    preferredTimeNote?: string;
    message?: string;
    shareMedicines: boolean;
  };
};

export function createActionDraft(
  accessToken: string,
  profileId: number,
  body: CreateActionDraftRequest,
  familyId?: number | null,
) {
  return requestJson<ActionDraft>(
    `/health-profiles/${profileId}/action-drafts`,
    { method: 'POST', accessToken, familyId, body },
  );
}

export function getActionDraft(
  accessToken: string,
  id: number,
  familyId?: number | null,
) {
  return requestJson<ActionDraft>(`/action-drafts/${id}`, {
    accessToken,
    familyId,
  });
}

export function cancelActionDraft(
  accessToken: string,
  id: number,
  familyId?: number | null,
) {
  return requestJson<ActionDraft>(`/action-drafts/${id}/cancel`, {
    method: 'POST',
    accessToken,
    familyId,
  });
}

/** Confirming the same draft again returns the first result. */
export function confirmActionDraft(
  accessToken: string,
  id: number,
  body: ConfirmActionDraftRequest,
  familyId?: number | null,
) {
  return requestJson<ActionDraft>(`/action-drafts/${id}/confirm`, {
    method: 'POST',
    accessToken,
    familyId,
    body,
    timeoutMs: CONFIRM_TIMEOUT_MS,
  }).then(saved => {
    // New medicines need their alarms now, not when the app is next opened.
    requestReminderSync();
    return saved;
  });
}
