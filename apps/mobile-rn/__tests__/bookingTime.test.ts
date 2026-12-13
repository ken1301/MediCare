import {
  defaultVietnamAppointmentDateTime,
  parseVietnamAppointmentDateTime,
  preferredAtFromDayAndTime,
  preferredDateTime,
  preferredTimeNote,
  requestTypeText,
  upcomingDays,
  vietnamDateQuery,
  vietnamDateQueryFromInstant,
  vietnamDateTimeInput,
  vietnamShiftForInstant,
} from '../src/screens/bookingTime';

describe('booking time chips', () => {
  it('starts tomorrow and names weekdays the Vietnamese way', () => {
    const days = upcomingDays(new Date(2026, 11, 7), 3);
    expect(days.map(day => `${day.short} ${day.day}`)).toEqual([
      'T3 8',
      'T4 9',
      'T5 10',
    ]);
    expect(days[1].label).toBe('Thứ Tư 9/12');
  });

  it('crosses month ends', () => {
    const days = upcomingDays(new Date(2026, 11, 30), 3);
    expect(days.map(day => day.label)).toEqual([
      'Thứ Năm 31/12',
      'Thứ Sáu 1/1',
      'Thứ Bảy 2/1',
    ]);
  });

  it('writes only the parts that were picked', () => {
    const [day] = upcomingDays(new Date(2026, 11, 8), 1);
    expect(preferredTimeNote(day, '10:30')).toBe('Thứ Tư 9/12 · 10:30');
    expect(preferredTimeNote(day)).toBe('Thứ Tư 9/12');
    expect(preferredTimeNote(undefined, '08:00')).toBe('08:00');
    expect(preferredTimeNote()).toBeUndefined();
    expect(requestTypeText('OFFLINE_CLINIC')).toBe('Khám tại cơ sở');
  });
});

describe('preferred day for the doctor schedule form', () => {
  const now = new Date(2026, 11, 8, 15, 0);

  it('reads the day and time the patient picked', () => {
    expect(preferredDateTime('Thứ Năm 10/12 · 10:30', now)).toEqual(
      new Date(2026, 11, 10, 10, 30),
    );
  });

  it('rolls an early-January pick into next year', () => {
    expect(preferredDateTime('Thứ Hai 4/1 · 08:00', now)).toEqual(
      new Date(2027, 0, 4, 8, 0),
    );
  });

  it('gives up on text without a day', () => {
    expect(preferredDateTime(undefined, now)).toBeNull();
    expect(preferredDateTime('Buổi sáng', now)).toBeNull();
  });
});

describe('Vietnam booking instants and capacity dates', () => {
  it('converts a selected day and time to an ISO instant in Vietnam time', () => {
    const day = { key: '2026-12-09', short: 'T4', day: 9, label: 'Thứ Tư 9/12' };
    const now = new Date('2026-12-08T00:00:00.000Z');
    expect(preferredAtFromDayAndTime(day, '10:30', now)).toBe(
      '2026-12-09T03:30:00.000Z',
    );
    expect(
      parseVietnamAppointmentDateTime(
        { date: '09/12/2026', time: '10:30' },
        now,
      ),
    ).toBe('2026-12-09T03:30:00.000Z');
    expect(vietnamDateTimeInput('2026-12-09T03:30:00.000Z')).toEqual({
      date: '09/12/2026',
      time: '10:30',
    });
  });

  it('uses Vietnam calendar and shift boundaries for capacity checks', () => {
    expect(upcomingDays(new Date('2026-12-08T17:30:00.000Z'), 1)[0].key).toBe(
      '2026-12-10',
    );
    expect(vietnamDateQuery('09/12/2026')).toBe('2026-12-09');
    expect(vietnamDateQuery('31/02/2026')).toBeNull();
    expect(vietnamDateQueryFromInstant('2026-12-08T17:30:00.000Z')).toBe(
      '2026-12-09',
    );
    expect(vietnamShiftForInstant('2026-12-09T04:59:00.000Z')).toBe(
      'morning',
    );
    expect(vietnamShiftForInstant('2026-12-09T05:00:00.000Z')).toBe(
      'afternoon',
    );
    expect(
      defaultVietnamAppointmentDateTime(new Date('2026-12-08T17:30:00Z')),
    ).toEqual({ date: '10/12/2026', time: '09:00' });
  });
});
