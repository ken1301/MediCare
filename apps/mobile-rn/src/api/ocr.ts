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
    timeoutMs: 20000,
  });
}

export function recognizePrescriptionImage(
  accessToken: string,
  imageBase64: string,
) {
  return requestJson<{ rawText: string; engine: string }>('/ocr/image', {
    method: 'POST',
    accessToken,
    body: { imageBase64, consentGiven: true },
    timeoutMs: 130000,
  });
}
