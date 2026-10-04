import { requestJson } from './http';

export type ParseOcrRequest = {
  rawText: string;
  consentGiven: boolean;
};

export type ParsedMedication = {
  medicineName: string;
  totalQuantity?: number;
  unit?: string;
  dosage?: string;
  frequency?: string;
  frequencySource?: string;
  frequencyRequiresReview: boolean;
  timesPerDay?: number;
  durationDays?: number;
  notes?: string;
};

export function parseOcrText(
  accessToken: string,
  request: ParseOcrRequest,
  idempotencyKey: string,
) {
  return requestJson<ParsedMedication[]>('/ocr/parse', {
    method: 'POST',
    accessToken,
    body: request,
    idempotencyKey,
  });
}
