import type { Medication } from '../src/api/medication';
import {
  isProfileReminded,
  medicationDoseTimes,
  parseReminderPreferences,
  planMedicationReminders,
  planMedicationRemindersWithCoverage,
} from '../src/notifications/medicationReminderPlan';

// 10:00 on 13/12/2026 in Vietnam (UTC+7).
const NOW = Date.parse('2026-12-13T03:00:00Z');

function vn(isoLocal: string) {
  return Date.parse(`${isoLocal}+07:00`);
}

function med(overrides: Partial<Medication> = {}): Medication {
  return {
    id: 1,
    healthProfileId: 5,
    medicineName: 'Amoxicillin',
    dosage: '500mg',
    frequency: 'TWICE_DAILY',
    timeSlots: ['08:00', '20:00'],
    startDate: '2026-12-10',
    status: 'ACTIVE',
    ...overrides,
  };
}

describe('medicationDoseTimes', () => {
  it('skips doses already past today and stops after the end date', () => {
    const times = medicationDoseTimes(med({ endDate: '2026-12-14' }), NOW);
    expect(times).toEqual([
      vn('2026-12-13T20:00:00'),
      vn('2026-12-14T08:00:00'),
      vn('2026-12-14T20:00:00'),
    ]);
  });

  it('keeps every-other-day doses anchored on the start date', () => {
    const times = medicationDoseTimes(
      med({
        frequency: 'EVERY_OTHER_DAY',
        timeSlots: ['21:00'],
        startDate: '2026-12-12',
      }),
      NOW,
    );
    expect(times).toEqual([
      vn('2026-12-14T21:00:00'),
      vn('2026-12-16T21:00:00'),
      vn('2026-12-18T21:00:00'),
    ]);
  });

  it('starts weekly doses on a future start date', () => {
    const times = medicationDoseTimes(
      med({
        frequency: 'WEEKLY',
        timeSlots: ['07:30'],
        startDate: '2026-12-15',
      }),
      NOW,
      14,
    );
    expect(times).toEqual([
      vn('2026-12-15T07:30:00'),
      vn('2026-12-22T07:30:00'),
    ]);
  });

  it('does not remind as-needed, finished or malformed schedules', () => {
    expect(medicationDoseTimes(med({ frequency: 'AS_NEEDED' }), NOW)).toEqual(
      [],
    );
    expect(medicationDoseTimes(med({ status: 'COMPLETED' }), NOW)).toEqual([]);
    expect(medicationDoseTimes(med({ timeSlots: ['ab'] }), NOW)).toEqual([]);
    expect(medicationDoseTimes(med({ endDate: '2026-12-12' }), NOW)).toEqual(
      [],
    );
  });
});

describe('planMedicationReminders', () => {
  const profile = { profileId: 5, familyId: 3, fullName: 'Bé An' };

  it('groups medicines due at the same minute into one notification', () => {
    const plan = planMedicationReminders(
      [
        {
          profile,
          medications: [
            med({ endDate: '2026-12-13' }),
            med({
              id: 2,
              medicineName: 'Vitamin D',
              dosage: undefined,
              timeSlots: ['20:00'],
              endDate: '2026-12-13',
            }),
          ],
        },
      ],
      NOW,
    );
    expect(plan).toEqual([
      {
        id: 1,
        triggerAt: vn('2026-12-13T20:00:00'),
        profileId: 5,
        familyId: 3,
        title: 'Đến giờ uống thuốc · Bé An',
        body: 'Amoxicillin (500mg), Vitamin D',
        publicBody: 'Mở khóa máy để xem chi tiết.',
      },
    ]);
  });

  it('leaves out a dose already marked as taken today', () => {
    const plan = planMedicationReminders(
      [
        {
          profile,
          medications: [med({ endDate: '2026-12-14' })],
          todayLogs: [
            {
              id: 9,
              medicationId: 1,
              medicineName: 'Amoxicillin',
              scheduledTime: '2026-12-13T13:00:00Z',
              status: 'TAKEN',
            },
          ],
        },
      ],
      NOW,
    );
    expect(plan.map(item => item.triggerAt)).toEqual([
      vn('2026-12-14T08:00:00'),
      vn('2026-12-14T20:00:00'),
    ]);
  });

  it('keeps only the soonest reminders up to the limit', () => {
    const plan = planMedicationReminders(
      [{ profile, medications: [med()] }],
      NOW,
      {
        limit: 3,
      },
    );
    expect(plan.map(item => item.id)).toEqual([1, 2, 3]);
    expect(plan[0].triggerAt).toBe(vn('2026-12-13T20:00:00'));
  });

  it('reports how many reminders fell beyond the device limit', () => {
    const coverage = planMedicationRemindersWithCoverage(
      [{ profile, medications: [med({ endDate: undefined })] }],
      NOW,
      { limit: 3 },
    );

    expect(coverage.reminders).toHaveLength(3);
    expect(coverage.total).toBeGreaterThan(coverage.reminders.length);
  });
});

describe('reminder preferences', () => {
  it('reminds editable profiles by default and honours explicit choices', () => {
    const preferences = parseReminderPreferences(
      JSON.stringify({ enabled: true, profiles: { 7: false, 8: true } }),
    );
    expect(isProfileReminded(preferences, 5, true)).toBe(true);
    expect(isProfileReminded(preferences, 6, false)).toBe(false);
    expect(isProfileReminded(preferences, 7, true)).toBe(false);
    expect(isProfileReminded(preferences, 8, false)).toBe(true);
  });

  it('turns everything off with the main switch and survives bad input', () => {
    const off = parseReminderPreferences('{"enabled":false}');
    expect(isProfileReminded(off, 5, true)).toBe(false);
    expect(parseReminderPreferences('not json').enabled).toBe(true);
  });
});
