import type { AuthSession } from '../src/api/auth';

jest.mock('../src/api/family', () => ({
  getMyFamilies: jest.fn(),
  getFamilyDetail: jest.fn(),
}));
jest.mock('../src/api/http', () => ({ requestJson: jest.fn() }));
jest.mock('../src/native/medicationReminders', () => ({
  cancelAllReminders: jest.fn(() => Promise.resolve()),
  loadReminderPreferences: jest.fn(() => Promise.resolve(null)),
  remindersSupported: jest.fn(() => true),
  requestNotificationPermission: jest.fn(() => Promise.resolve(true)),
  scheduleReminders: jest.fn((plan: unknown[]) => Promise.resolve(plan.length)),
}));

const family = jest.requireMock('../src/api/family');
const http = jest.requireMock('../src/api/http');
const native = jest.requireMock('../src/native/medicationReminders');

import { updateMedication } from '../src/api/medication';
import { syncMedicationReminders } from '../src/notifications/medicationReminderSync';
import { subscribeReminderSync } from '../src/notifications/reminderSyncSignal';

const NOW = Date.parse('2026-12-13T03:00:00Z');
const session = {
  accessToken: 'token',
  profileId: 10,
  user: {
    id: 1,
    email: 'me@rn-local.example.test',
    fullName: 'Mẹ',
    role: 'USER',
  },
} as AuthSession;

function medication(id: number, name: string) {
  return {
    id,
    healthProfileId: 0,
    medicineName: name,
    frequency: 'ONCE_DAILY',
    timeSlots: ['20:00'],
    startDate: '2026-12-01',
    endDate: '2026-12-13',
    status: 'ACTIVE',
  };
}

beforeEach(() => {
  jest.clearAllMocks();
  native.loadReminderPreferences.mockResolvedValue(null);
  family.getMyFamilies.mockResolvedValue([{ id: 3, name: 'Nhà An' }]);
  family.getFamilyDetail.mockResolvedValue({
    id: 3,
    name: 'Nhà An',
    members: [
      { profileId: 10, fullName: 'Mẹ', role: 'OWNER', isEditable: true },
      { profileId: 11, fullName: 'Bé An', role: 'CHILD', isEditable: true },
      { profileId: 12, fullName: 'Ông', role: 'MEMBER', isEditable: false },
    ],
  });
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    const profileId = Number(/health-profiles\/(\d+)/.exec(path)?.[1]);
    return Promise.resolve({
      content: [medication(profileId, `Thuốc ${profileId}`)],
      last: true,
    });
  });
});

it('reminds editable profiles and skips view-only ones by default', async () => {
  const result = await syncMedicationReminders(session, { now: NOW });

  expect(result.targets.map(target => target.profileId)).toEqual([10, 11, 12]);
  const plan = native.scheduleReminders.mock.calls[0][0];
  expect(plan.map((item: { title: string }) => item.title)).toEqual([
    'Đến giờ uống thuốc · Mẹ',
    'Đến giờ uống thuốc · Bé An',
  ]);
  expect(plan[0].familyId).toBe(3);
  expect(result.scheduled).toBe(2);
  // Medicines of the view-only profile are not even fetched.
  expect(http.requestJson).not.toHaveBeenCalledWith(
    expect.stringContaining('/health-profiles/12/'),
    expect.anything(),
  );
});

it('follows the per-profile choices and asks for permission once there is a plan', async () => {
  native.loadReminderPreferences.mockResolvedValue(
    JSON.stringify({ enabled: true, profiles: { 11: false, 12: true } }),
  );

  await syncMedicationReminders(session, { now: NOW, askPermission: true });

  const plan = native.scheduleReminders.mock.calls[0][0];
  expect(plan.map((item: { profileId: number }) => item.profileId)).toEqual([
    10, 12,
  ]);
  expect(native.requestNotificationPermission).toHaveBeenCalledTimes(1);
});

it('clears every alarm when reminders are turned off', async () => {
  native.loadReminderPreferences.mockResolvedValue('{"enabled":false}');

  const result = await syncMedicationReminders(session, {
    now: NOW,
    askPermission: true,
  });

  expect(result.scheduled).toBe(0);
  expect(native.scheduleReminders).not.toHaveBeenCalled();
  expect(native.cancelAllReminders).toHaveBeenCalled();
  expect(native.requestNotificationPermission).not.toHaveBeenCalled();
});

it('keeps the other profiles when one profile fails to load', async () => {
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    if (path.includes('/health-profiles/11/')) {
      return Promise.reject(new Error('403'));
    }
    return Promise.resolve({ content: [medication(10, 'Thuốc')], last: true });
  });

  const result = await syncMedicationReminders(session, { now: NOW });

  expect(result.scheduled).toBe(1);
});

it('asks for a new sync after a schedule is saved', async () => {
  const listener = jest.fn();
  const unsubscribe = subscribeReminderSync(listener);
  http.requestJson.mockResolvedValue(medication(1, 'Thuốc'));

  await updateMedication('token', 1, { timeSlots: ['21:00'] }, 3);
  unsubscribe();

  expect(listener).toHaveBeenCalledTimes(1);
});
