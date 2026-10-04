import {
  clampPickerDate,
  formatPickerValue,
  parsePickerValue,
} from '../src/components/pickerValue';

describe('native picker value adapter', () => {
  const fallback = new Date(2000, 0, 1, 9, 0);

  it('uses local calendar days without UTC drift', () => {
    expect(formatPickerValue(new Date(2026, 9, 5), 'iso-date')).toBe(
      '2026-10-05',
    );
    expect(formatPickerValue(new Date(2026, 9, 5), 'display-date')).toBe(
      '05/10/2026',
    );
    expect(
      parsePickerValue('05/10/2026', 'display-date', fallback).getDate(),
    ).toBe(5);
  });

  it('rejects impossible typed dates and keeps the safe fallback', () => {
    expect(parsePickerValue('2026-02-30', 'iso-date', fallback).getTime()).toBe(
      fallback.getTime(),
    );
    expect(
      parsePickerValue('31/02/2026', 'display-date', fallback).getTime(),
    ).toBe(fallback.getTime());
  });

  it('round-trips 24-hour time and clamps dates to allowed range', () => {
    const chosen = parsePickerValue('14:07', 'time', fallback);
    expect(formatPickerValue(chosen, 'time')).toBe('14:07');
    const min = new Date(2026, 9, 5);
    expect(clampPickerDate(new Date(2026, 9, 4), min).getTime()).toBe(
      min.getTime(),
    );
  });
});
