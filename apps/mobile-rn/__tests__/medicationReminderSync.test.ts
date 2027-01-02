import type { AuthSession } from '../src/api/auth';

jest.mock('../src/api/family', () => ({
  getMyFamilies: jest.fn(),
  getFamilyDetail: jest.fn(),
}));
jest.mock('../src/api/http', () => ({ requestJson: jest.fn() }));
jest.mock('../src/native/medicationReminders', () => ({
  cancelAllReminders: jest.fn(() => Promise.resolve()),
  loadReminderPreferences: jest.fn(() => Promise.resolve(null)),
  replaceReminderProfiles: jest.fn((plan: unknown[]) =>
    Promise.resolve({ scheduled: plan.length, omitted: 0 }),
  ),
  remindersSupported: jest.fn(() => true),
  requestNotificationPermission: jest.fn(() => Promise.resolve(true)),
  scheduleReminders: jest.fn((plan: unknown[]) => Promise.resolve(plan.length)),
}));

const family = jest.requireMock('../src/api/family');
const http = jest.requireMock('../src/api/http');
const native = jest.requireMock('../src/native/medicationReminders');

import { confirmActionDraft } from '../src/api/actionDrafts';
import { updateMedication } from '../src/api/medication';
import {
  clearMedicationReminderPlan,
  syncMedicationReminders,
} from '../src/notifications/medicationReminderSync';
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
  const plan = native.replaceReminderProfiles.mock.calls[0][0];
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

  const plan = native.replaceReminderProfiles.mock.calls[0][0];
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
  expect(native.cancelAllReminders).toHaveBeenCalled();
  expect(native.replaceReminderProfiles).not.toHaveBeenCalled();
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
  const scope = native.replaceReminderProfiles.mock.calls[0][1];
  expect(scope.reconciledProfileIds).toContain(10);
  expect(scope.reconciledProfileIds).not.toContain(11);
});

it('keeps a profile unchanged when its dose-log fetch fails', async () => {
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today?profileId=11')) {
      return Promise.reject(new Error('offline'));
    }
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    const profileId = Number(/health-profiles\/(\d+)/.exec(path)?.[1]);
    return Promise.resolve({
      content: [medication(profileId, `Thuốc ${profileId}`)],
      last: true,
    });
  });

  const result = await syncMedicationReminders(session, { now: NOW });

  const plan = native.replaceReminderProfiles.mock.calls[0][0];
  const scope = native.replaceReminderProfiles.mock.calls[0][1];
  expect(plan.map((item: { profileId: number }) => item.profileId)).toEqual([
    10,
  ]);
  expect(scope.reconciledProfileIds).not.toContain(11);
  expect(scope.currentProfileIds).toContain(11);
  expect(result.warnings).toContain(
    'Chưa tải được thuốc hoặc nhật ký của Bé An; lời nhắc đã biết được giữ lại. Thử lại khi có kết nối.',
  );
});

it('removes reminders for a profile whose access was revoked', async () => {
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    if (path.includes('/health-profiles/11/')) {
      return Promise.reject({ status: 403 });
    }
    const profileId = Number(/health-profiles\/(\d+)/.exec(path)?.[1]);
    return Promise.resolve({
      content: [medication(profileId, `Thuốc ${profileId}`)],
      last: true,
    });
  });

  const result = await syncMedicationReminders(session, { now: NOW });
  const scope = native.replaceReminderProfiles.mock.calls[0][1];

  expect(scope.reconciledProfileIds).toContain(11);
  expect(scope.ownerUserId).toBe(1);
  expect(result.targets.map(target => target.profileId)).toContain(10);
});

it('does not clear alarms when family discovery fails', async () => {
  family.getMyFamilies.mockRejectedValueOnce(new Error('offline'));

  await expect(syncMedicationReminders(session, { now: NOW })).rejects.toThrow(
    'offline',
  );

  expect(native.replaceReminderProfiles).not.toHaveBeenCalled();
  expect(native.cancelAllReminders).not.toHaveBeenCalled();
});

it('warns when the seven-day plan exceeds the 120-alarm device cap', async () => {
  family.getFamilyDetail.mockResolvedValue({
    id: 3,
    name: 'Nhà An',
    members: Array.from({ length: 18 }, (_, index) => ({
      profileId: 10 + index,
      fullName: `Thành viên ${index + 1}`,
      role: index === 0 ? 'OWNER' : 'CHILD',
      isEditable: true,
    })),
  });
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    const profileId = Number(/health-profiles\/(\d+)/.exec(path)?.[1]);
    return Promise.resolve({
      content: [medication(profileId, `Thuốc ${profileId}`)].map(item => ({
        ...item,
        endDate: undefined,
      })),
      last: true,
    });
  });

  const result = await syncMedicationReminders(session, { now: NOW });
  const plan = native.replaceReminderProfiles.mock.calls[0][0];

  expect(plan).toHaveLength(120);
  expect(result.warnings.join(' ')).toContain('120 trong 126 lần nhắc');
});

it('serializes logout clearing and ignores a late in-flight fetch result', async () => {
  let finishLogs!: (logs: never[]) => void;
  let signalLogsStarted!: () => void;
  const logsStarted = new Promise<void>(resolve => {
    signalLogsStarted = resolve;
  });
  http.requestJson.mockImplementation((path: string) => {
    if (path.startsWith('/medications/today?profileId=10')) {
      signalLogsStarted();
      return new Promise(resolve => {
        finishLogs = resolve;
      });
    }
    if (path.startsWith('/medications/today')) return Promise.resolve([]);
    const profileId = Number(/health-profiles\/(\d+)/.exec(path)?.[1]);
    return Promise.resolve({
      content: [medication(profileId, `Thuốc ${profileId}`)],
      last: true,
    });
  });

  const pending = syncMedicationReminders(session, { now: NOW });
  await logsStarted;
  await clearMedicationReminderPlan();
  expect(native.cancelAllReminders).toHaveBeenCalledTimes(1);

  finishLogs([]);
  const result = await pending;

  expect(result.applied).toBe(false);
  expect(native.replaceReminderProfiles).not.toHaveBeenCalled();
});

it('asks for a new sync after a schedule is saved', async () => {
  const listener = jest.fn();
  const unsubscribe = subscribeReminderSync(listener);
  http.requestJson.mockResolvedValue(medication(1, 'Thuốc'));

  await updateMedication('token', 1, { timeSlots: ['21:00'] }, 3);
  unsubscribe();

  expect(listener).toHaveBeenCalledTimes(1);
});

it('asks for a new sync after a checked prescription is saved', async () => {
  const listener = jest.fn();
  const unsubscribe = subscribeReminderSync(listener);
  http.requestJson.mockResolvedValue({ id: 5, type: 'MEDICATION_BATCH' });

  await confirmActionDraft('token', 5, { acceptedCheckHash: 'h' }, 3);
  unsubscribe();

  expect(listener).toHaveBeenCalledTimes(1);
});

it('keeps the reminders when a prescription could not be saved', async () => {
  const listener = jest.fn();
  const unsubscribe = subscribeReminderSync(listener);
  http.requestJson.mockRejectedValue(new Error('offline'));

  await expect(confirmActionDraft('token', 5, {}, 3)).rejects.toThrow();
  unsubscribe();

  expect(listener).not.toHaveBeenCalled();
});
