import {
  buildOcrMedicationRequest,
  createOcrDraft,
  inclusiveEndDate,
  type OcrMedicationDraft,
} from '../src/screens/ocrMedicationDraft';

const valid = (): OcrMedicationDraft => ({
  ...createOcrDraft({
    medicineName: 'Test medicine',
    frequency: 'TWICE_DAILY',
    frequencyRequiresReview: false,
    durationDays: 5,
  }),
  startDate: '2026-11-02',
  timeSlots: ['20:00', '08:00'],
  confirmed: true,
});

describe('OCR medication review contract', () => {
  it('never guesses dose or times and requires explicit confirmation', () => {
    const draft = createOcrDraft({
      medicineName: 'Test',
      frequencyRequiresReview: true,
    });
    expect(draft.timeSlots).toEqual([]);
    expect(draft.doseQuantityInput).toBe('');
    expect(draft.confirmed).toBe(false);
  });
  it('builds a complete schedule with an inclusive end date', () => {
    expect(buildOcrMedicationRequest(valid())).toMatchObject({
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      startDate: '2026-11-02',
      endDate: '2026-11-06',
    });
  });
  it('handles one-day courses and month boundaries', () => {
    expect(inclusiveEndDate('2026-11-02', 1)).toBe('2026-11-02');
    expect(inclusiveEndDate('2028-02-28', 3)).toBe('2028-03-01');
  });
  it.each([
    { frequency: 'CUSTOM' },
    { frequency: 'SPECIFIC_DAYS' },
    { frequency: undefined },
    { frequencyRequiresReview: true },
    { confirmed: false },
    { medicineName: '' },
    { timeSlots: [] },
    { timeSlots: ['08:00'] },
    { timeSlots: ['08:00', '08:00'] },
    { timeSlots: ['24:00', '08:00'] },
    { timeSlots: ['', '08:00'] },
    { startDate: '2026-02-30' },
    { durationInput: '0' },
    { durationInput: '-1' },
    { durationInput: '1.5' },
    { doseQuantityInput: '0.5' },
    { doseUnit: 'TABLET' },
    { doseQuantityInput: '0', doseUnit: 'TABLET' },
  ] as Partial<OcrMedicationDraft>[])(
    'rejects invalid or unconfirmed fields %j',
    patch => {
      expect(() =>
        buildOcrMedicationRequest({ ...valid(), ...patch }),
      ).toThrow();
    },
  );
  it('supports fractional doses explicitly supplied by the user', () => {
    expect(
      buildOcrMedicationRequest({
        ...valid(),
        doseQuantityInput: '0,5',
        doseUnit: 'TABLET',
      }),
    ).toMatchObject({ doseQuantity: 0.5, doseUnit: 'TABLET' });
  });
  it('does not schedule reminders for as-needed medication', () => {
    expect(
      buildOcrMedicationRequest({
        ...valid(),
        frequency: 'AS_NEEDED',
        timeSlots: [],
      }),
    ).toMatchObject({ timeSlots: undefined, timesPerDay: undefined });
  });
});
