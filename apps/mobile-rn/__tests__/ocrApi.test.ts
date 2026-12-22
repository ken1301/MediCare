import { requestJson } from '../src/api/http';
import { OCR_PARSE_TIMEOUT_MS, parseOcrText } from '../src/api/ocr';

jest.mock('../src/api/http', () => ({
  requestJson: jest.fn().mockResolvedValue([]),
}));

describe('parseOcrText', () => {
  it('waits longer than the backend waits for the AI', async () => {
    await parseOcrText(
      'token',
      { rawText: '1. Cefuroxim 250mg', consentGiven: true },
      'key-1',
    );

    expect(requestJson).toHaveBeenCalledWith(
      '/ocr/parse',
      expect.objectContaining({
        method: 'POST',
        idempotencyKey: 'key-1',
        timeoutMs: OCR_PARSE_TIMEOUT_MS,
      }),
    );
    // The backend gives the AI service 16 s (AI_SERVICE_TIMEOUT_MS).
    expect(OCR_PARSE_TIMEOUT_MS).toBeGreaterThan(16000);
  });
});
