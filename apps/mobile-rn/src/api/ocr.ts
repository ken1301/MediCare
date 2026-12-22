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

/**
 * The backend waits up to 16 s for the AI service (AI_SERVICE_TIMEOUT_MS); the default
 * 8 s client timeout gave up first and showed a generic error. Same budget as chat send.
 */
export const OCR_PARSE_TIMEOUT_MS = 25000;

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
    timeoutMs: OCR_PARSE_TIMEOUT_MS,
  });
}
