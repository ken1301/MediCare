import {
  NativeEventEmitter,
  NativeModules,
  PermissionsAndroid,
  Platform,
} from 'react-native';
import type { PlannedReminder } from '../notifications/medicationReminderPlan';

export type OpenedReminder = { profileId: number; familyId: number | null };

export type ReminderStatus = {
  notificationsEnabled: boolean;
  exactAlarms: boolean;
};

type ReminderModule = {
  replaceReminders: (planJson: string) => Promise<number>;
  replaceReminderProfiles: (
    planJson: string,
    scopeJson: string,
  ) => Promise<ReminderScheduleResult>;
  cancelAll: () => Promise<void>;
  getStatus: () => Promise<ReminderStatus>;
  getPreferences: (userId: number) => Promise<string | null>;
  setPreferences: (userId: number, json: string) => Promise<void>;
  consumeLaunchReminder: () => Promise<OpenedReminder | null>;
  openExactAlarmSettings: () => Promise<boolean>;
};

export type ReminderScheduleResult = { scheduled: number; omitted: number };

export type ReminderPlanScope = {
  ownerUserId: number;
  currentProfileIds: number[];
  reconciledProfileIds: number[];
  activeFamilyIds: number[];
  completeFamilyIds: number[];
  revokedFamilyIds: number[];
};

const OPENED_EVENT = 'MedicareReminderOpened';

function nativeModule(): ReminderModule | undefined {
  return Platform.OS === 'android'
    ? (NativeModules.MedicareReminders as ReminderModule | undefined)
    : undefined;
}

/** False on iOS and on builds without the native module. */
export function remindersSupported() {
  return Boolean(nativeModule());
}

export async function scheduleReminders(plan: PlannedReminder[]) {
  const module = nativeModule();
  if (!module) return 0;
  return module.replaceReminders(JSON.stringify(plan));
}

/** Replace only known profiles and preserve reminders for temporarily unavailable profiles. */
export async function replaceReminderProfiles(
  plan: PlannedReminder[],
  scope: ReminderPlanScope,
): Promise<ReminderScheduleResult> {
  const module = nativeModule();
  if (!module) return { scheduled: 0, omitted: 0 };
  return module.replaceReminderProfiles(
    JSON.stringify(plan),
    JSON.stringify(scope),
  );
}

export async function cancelAllReminders() {
  await nativeModule()?.cancelAll();
}

export async function getReminderStatus(): Promise<ReminderStatus | null> {
  return (await nativeModule()?.getStatus()) ?? null;
}

export async function loadReminderPreferences(userId: number) {
  return (await nativeModule()?.getPreferences(userId)) ?? null;
}

export async function saveReminderPreferences(userId: number, json: string) {
  await nativeModule()?.setPreferences(userId, json);
}

export async function openExactAlarmSettings() {
  return (await nativeModule()?.openExactAlarmSettings()) ?? false;
}

export async function consumeLaunchReminder() {
  return (await nativeModule()?.consumeLaunchReminder()) ?? null;
}

export function onReminderOpened(listener: (reminder: OpenedReminder) => void) {
  const module = nativeModule();
  if (!module) return () => {};
  const emitter = new NativeEventEmitter(NativeModules.MedicareReminders);
  const subscription = emitter.addListener(OPENED_EVENT, event =>
    listener(event as OpenedReminder),
  );
  return () => subscription.remove();
}

/** Android 13+ needs a runtime grant before any notification can show. */
export async function requestNotificationPermission(): Promise<boolean> {
  if (Platform.OS !== 'android') return false;
  if (Number(Platform.Version) < 33) return true;
  const permission = PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS;
  if (await PermissionsAndroid.check(permission)) return true;
  const result = await PermissionsAndroid.request(permission, {
    title: 'Cho phép thông báo',
    message: 'MediCare cần quyền thông báo để nhắc bạn khi đến giờ uống thuốc.',
    buttonPositive: 'Cho phép',
    buttonNegative: 'Để sau',
  });
  return result === PermissionsAndroid.RESULTS.GRANTED;
}
