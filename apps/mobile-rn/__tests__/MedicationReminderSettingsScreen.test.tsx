import React from 'react';
import { Switch, Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import type { AuthSession } from '../src/api/auth';
import { MedicationReminderSettingsScreen } from '../src/screens/MedicationReminderSettingsScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/native/medicationReminders', () => ({
  getReminderStatus: jest.fn(() =>
    Promise.resolve({ notificationsEnabled: true, exactAlarms: false }),
  ),
  openExactAlarmSettings: jest.fn(() => Promise.resolve(true)),
  remindersSupported: jest.fn(() => true),
  requestNotificationPermission: jest.fn(() => Promise.resolve(true)),
  saveReminderPreferences: jest.fn(() => Promise.resolve()),
}));
jest.mock('../src/notifications/medicationReminderSync', () => ({
  syncMedicationReminders: jest.fn(),
}));

const native = jest.requireMock('../src/native/medicationReminders');
const reminderSync = jest.requireMock(
  '../src/notifications/medicationReminderSync',
);

const session = {
  accessToken: 'token',
  profileId: 10,
  user: { id: 1, email: 'me@rn-local.example.test', role: 'USER' },
} as AuthSession;

function result(profiles: Record<string, boolean> = {}, enabled = true) {
  return {
    applied: true,
    scheduled: 3,
    preferences: { enabled, profiles },
    warnings: [],
    targets: [
      {
        profileId: 10,
        familyId: 3,
        fullName: 'Mẹ',
        familyName: 'Nhà An',
        canEdit: true,
      },
      {
        profileId: 12,
        familyId: 3,
        fullName: 'Ông',
        familyName: 'Nhà An',
        canEdit: false,
      },
    ],
  };
}

async function render() {
  let tree!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    tree = ReactTestRenderer.create(
      <MedicationReminderSettingsScreen
        session={session}
        colors={getColors('light')}
        onBack={jest.fn()}
      />,
    );
  });
  return tree;
}

function switchFor(tree: ReactTestRenderer.ReactTestRenderer, label: string) {
  return tree.root.findAll(
    node => node.type === Switch && node.props.accessibilityLabel === label,
  )[0];
}

function texts(tree: ReactTestRenderer.ReactTestRenderer) {
  return tree.root
    .findAllByType(Text)
    .map(node => [node.props.children].flat().join(''));
}

beforeEach(() => {
  jest.clearAllMocks();
  reminderSync.syncMedicationReminders.mockResolvedValue(result());
});

it('marks view-only profiles and leaves them off by default', async () => {
  const tree = await render();

  expect(switchFor(tree, 'Nhắc thuốc cho Mẹ').props.value).toBe(true);
  expect(switchFor(tree, 'Nhắc thuốc cho Ông').props.value).toBe(false);
  expect(texts(tree)).toContain('Nhà An · Chỉ xem');
  expect(texts(tree)).toContain(
    'Đã đặt 3 lần nhắc. Lịch được lập trước 7 ngày.',
  );
  // Without the exact-alarm grant the screen offers the system page.
  expect(texts(tree)).toContain('Cho phép báo đúng giờ');
});

it('saves a per-profile choice and reschedules', async () => {
  const tree = await render();
  reminderSync.syncMedicationReminders.mockResolvedValue(result({ 12: true }));

  await ReactTestRenderer.act(async () => {
    switchFor(tree, 'Nhắc thuốc cho Ông').props.onValueChange(true);
  });

  expect(native.saveReminderPreferences).toHaveBeenCalledWith(
    1,
    JSON.stringify({ enabled: true, profiles: { 12: true } }),
  );
  expect(reminderSync.syncMedicationReminders).toHaveBeenLastCalledWith(
    session,
    { askPermission: true },
  );
  expect(switchFor(tree, 'Nhắc thuốc cho Ông').props.value).toBe(true);
});

it('turns every reminder off with the main switch', async () => {
  const tree = await render();
  reminderSync.syncMedicationReminders.mockResolvedValue(result({}, false));

  await ReactTestRenderer.act(async () => {
    switchFor(tree, 'Bật hoặc tắt nhắc uống thuốc').props.onValueChange(false);
  });

  expect(native.saveReminderPreferences).toHaveBeenCalledWith(
    1,
    JSON.stringify({ enabled: false, profiles: {} }),
  );
  expect(switchFor(tree, 'Nhắc thuốc cho Mẹ').props.disabled).toBe(true);
  expect(texts(tree)).toContain('Đã tắt nhắc uống thuốc trên điện thoại này.');
});

it('shows reminder coverage warnings and the seven-day refresh window', async () => {
  reminderSync.syncMedicationReminders.mockResolvedValue({
    ...result(),
    warnings: ['Thiết bị chưa lập được 4 lần nhắc do giới hạn.'],
  });

  const tree = await render();

  expect(texts(tree)).toContain(
    'Thiết bị chưa lập được 4 lần nhắc do giới hạn.',
  );
  expect(texts(tree).join(' ')).toContain('lập trước 7 ngày');
});
