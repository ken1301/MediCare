import {
  displayIsoDate,
  maskDisplayDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from '../src/screens/localCalendarDate';

describe('local calendar dates', () => {
  it('formats the local day without UTC conversion', () => {
    expect(todayLocalIsoDate(new Date(2026, 9, 5, 23, 30))).toBe('2026-10-05');
    expect(displayIsoDate('2026-10-05')).toBe('05/10/2026');
  });

  it('validates day, month and leap year before producing LocalDate', () => {
    expect(parseDisplayDate('29/02/2028')).toBe('2028-02-29');
    expect(parseDisplayDate('29/02/2027')).toBeNull();
    expect(parseDisplayDate('31/04/2028')).toBeNull();
    expect(parseDisplayDate('5/10/2026')).toBeNull();
  });

  it('adds separators for numeric input and permits backspace at them', () => {
    expect(maskDisplayDate('06')).toBe('06/');
    expect(maskDisplayDate('06', '06/')).toBe('0');
    expect(maskDisplayDate('06102026')).toBe('06/10/2026');
    expect(maskDisplayDate('06/10/2026')).toBe('06/10/2026');
  });
});
