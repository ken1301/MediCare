import {
  defaultAppointmentDateTime,
  maskAppointmentTime,
  parseAppointmentDateTime,
} from '../src/screens/appointmentDateTime';

describe('appointment local date/time', () => {
  const now = new Date(2026, 9, 5, 8, 0);

  it('defaults to tomorrow at 09:00 in local time across a month boundary', () => {
    expect(defaultAppointmentDateTime(new Date(2026, 9, 31, 23, 30))).toEqual({
      date: '01/11/2026',
      time: '09:00',
    });
  });

  it('converts a valid local appointment to the backend Instant', () => {
    expect(
      parseAppointmentDateTime({ date: '06/10/2026', time: '09:30' }, now),
    ).toBe(new Date(2026, 9, 6, 9, 30).toISOString());
  });

  it.each([
    { date: '31/02/2027', time: '09:00' },
    { date: '29/02/2027', time: '09:00' },
    { date: '6/10/2026', time: '09:00' },
    { date: '06/10/2026', time: '25:00' },
    { date: '06/10/2026', time: '09:60' },
    { date: '05/10/2026', time: '07:59' },
  ])('rejects invalid or past input $date $time', input => {
    expect(parseAppointmentDateTime(input, now)).toBeNull();
  });

  it('accepts leap day in a leap year', () => {
    expect(
      parseAppointmentDateTime({ date: '29/02/2028', time: '09:00' }, now),
    ).toBe(new Date(2028, 1, 29, 9, 0).toISOString());
  });

  it('adds a colon for numeric input and permits backspace at it', () => {
    expect(maskAppointmentTime('09')).toBe('09:');
    expect(maskAppointmentTime('09', '09:')).toBe('0');
    expect(maskAppointmentTime('0930')).toBe('09:30');
  });
});
