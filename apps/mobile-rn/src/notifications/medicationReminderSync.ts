import { getFamilyDetail, getMyFamilies } from '../api/family';
import {
  getMedications,
  getTodayMedicationLogs,
  type Medication,
  type MedicationLog,
} from '../api/medication';
import type { AuthSession } from '../api/auth';
import {
  cancelAllReminders,
  loadReminderPreferences,
  remindersSupported,
  replaceReminderProfiles,
  requestNotificationPermission,
} from '../native/medicationReminders';
import {
  isProfileReminded,
  parseReminderPreferences,
  planMedicationRemindersWithCoverage,
  type ProfileMedications,
  type ReminderPreferences,
} from './medicationReminderPlan';

const MAX_MEDICATION_PAGES = 5;

export type ReminderTarget = {
  profileId: number;
  familyId: number | null;
  fullName: string;
  familyName?: string;
  canEdit: boolean;
};

type TargetSnapshot = {
  targets: ReminderTarget[];
  activeFamilyIds: number[];
  completeFamilyIds: number[];
  revokedFamilyIds: number[];
  warnings: string[];
};

type LoadedMedications = { medications: Medication[]; complete: boolean };

function errorStatus(error: unknown): number | null {
  if (typeof error !== 'object' || error === null || !('status' in error)) {
    return null;
  }
  const status = Number((error as { status?: unknown }).status);
  return Number.isFinite(status) ? status : null;
}

function unique<T>(values: T[]): T[] {
  return [...new Set(values)];
}

/**
 * Profiles in a family whose membership list could not be loaded are left untouched. Confirmed
 * access loss is reported separately so the native scheduler can remove that family's alarms.
 */
async function loadTargetSnapshot(
  session: AuthSession,
): Promise<TargetSnapshot> {
  const families = await getMyFamilies(session.accessToken);
  const details = await Promise.all(
    families.map(async family => {
      try {
        return {
          family,
          detail: await getFamilyDetail(session.accessToken, family.id),
          error: null,
        };
      } catch (error) {
        if (errorStatus(error) === 401) throw error;
        return { family, detail: null, error };
      }
    }),
  );

  const targets = new Map<number, ReminderTarget>();
  const completeFamilyIds: number[] = [];
  const revokedFamilyIds: number[] = [];
  const warnings: string[] = [];
  for (const { family, detail, error } of details) {
    if (!detail) {
      const status = errorStatus(error);
      if (status === 403 || status === 404) {
        revokedFamilyIds.push(family.id);
      } else {
        warnings.push(
          `Chưa tải được thành viên ${family.name}; lời nhắc đã biết của gia đình này được giữ lại.`,
        );
      }
      continue;
    }
    completeFamilyIds.push(family.id);
    for (const member of detail.members ?? []) {
      if (!member.profileId || member.profileId <= 0) continue;
      const existing = targets.get(member.profileId);
      const canEdit = member.isEditable === true;
      if (existing && (existing.canEdit || !canEdit)) continue;
      targets.set(member.profileId, {
        profileId: member.profileId,
        familyId: family.id,
        fullName: member.fullName.trim(),
        familyName: family.name,
        canEdit,
      });
    }
  }

  const ownId = session.profileId;
  if (ownId && ownId > 0 && !targets.has(ownId)) {
    targets.set(ownId, {
      profileId: ownId,
      familyId: null,
      fullName: session.user.fullName?.trim() || 'Bạn',
      canEdit: true,
    });
  }

  return {
    targets: [...targets.values()],
    activeFamilyIds: families.map(family => family.id),
    completeFamilyIds,
    revokedFamilyIds,
    warnings,
  };
}

/** Profiles the user can reach: their own, plus member profiles of their families. */
export async function loadReminderTargets(
  session: AuthSession,
): Promise<ReminderTarget[]> {
  return (await loadTargetSnapshot(session)).targets;
}

async function loadAllMedications(
  session: AuthSession,
  target: ReminderTarget,
): Promise<LoadedMedications> {
  const medications: Medication[] = [];
  for (let page = 0; page < MAX_MEDICATION_PAGES; page += 1) {
    const result = await getMedications(
      session.accessToken,
      target.profileId,
      target.familyId,
      page,
    );
    medications.push(...result.content);
    if (result.last !== false) return { medications, complete: true };
    if (result.content.length === 0) return { medications, complete: false };
  }
  return { medications, complete: false };
}

export async function getReminderPreferences(userId: number) {
  return parseReminderPreferences(await loadReminderPreferences(userId));
}

export type ReminderSyncResult = {
  applied: boolean;
  scheduled: number;
  targets: ReminderTarget[];
  preferences: ReminderPreferences;
  warnings: string[];
};

const syncRevision = new Map<number, number>();
let nativeWriteQueue: Promise<void> = Promise.resolve();

function nextRevision(userId: number) {
  const next = (syncRevision.get(userId) ?? 0) + 1;
  syncRevision.set(userId, next);
  return next;
}

/** Invalidate an in-flight sync as soon as its owning session is no longer current. */
export function invalidateReminderSyncs(userId?: number) {
  if (userId !== undefined) {
    nextRevision(userId);
    return;
  }
  for (const id of syncRevision.keys()) nextRevision(id);
}

function enqueueNativeWrite<T>(write: () => Promise<T>): Promise<T> {
  const result = nativeWriteQueue.then(write, write);
  nativeWriteQueue = result.then(
    () => undefined,
    () => undefined,
  );
  return result;
}

/** Logout and account changes invalidate fetches before their queued native clear runs. */
export function clearMedicationReminderPlan() {
  invalidateReminderSyncs();
  return enqueueNativeWrite(() => cancelAllReminders());
}

function emptyResult(
  preferences: ReminderPreferences,
  targets: ReminderTarget[] = [],
  warnings: string[] = [],
  applied = true,
): ReminderSyncResult {
  return { applied, scheduled: 0, targets, preferences, warnings };
}

/**
 * Rebuild only profiles whose medication list and today's dose log both loaded completely.
 * Transient failures keep their current native alarms; confirmed permission loss removes them.
 */
export async function syncMedicationReminders(
  session: AuthSession,
  options: {
    askPermission?: boolean;
    now?: number;
    isCurrent?: () => boolean;
  } = {},
): Promise<ReminderSyncResult> {
  const userId = session.user.id;
  if (!userId) return emptyResult(parseReminderPreferences(null), [], [], false);

  const revision = nextRevision(userId);
  const isCurrent = () =>
    syncRevision.get(userId) === revision && (options.isCurrent?.() ?? true);
  const preferences = await getReminderPreferences(userId);
  if (!isCurrent()) return emptyResult(preferences, [], [], false);
  if (!remindersSupported()) return emptyResult(preferences);

  if (!preferences.enabled) {
    const cleared = await enqueueNativeWrite(async () => {
      if (!isCurrent()) return false;
      await cancelAllReminders();
      return true;
    });
    if (!cleared) return emptyResult(preferences, [], [], false);
    const snapshot = await loadTargetSnapshot(session);
    return emptyResult(preferences, snapshot.targets, snapshot.warnings);
  }

  const snapshot = await loadTargetSnapshot(session);
  if (!isCurrent()) return emptyResult(preferences, [], [], false);

  const chosen = snapshot.targets.filter(target =>
    isProfileReminded(preferences, target.profileId, target.canEdit),
  );
  const loaded = await Promise.all(
    chosen.map(async target => {
      const [medicationResult, logResult] = await Promise.allSettled([
        loadAllMedications(session, target),
        getTodayMedicationLogs(
          session.accessToken,
          target.profileId,
          target.familyId,
        ),
      ]);
      const medicationError =
        medicationResult.status === 'rejected'
          ? medicationResult.reason
          : null;
      const logError = logResult.status === 'rejected' ? logResult.reason : null;
      return {
        target,
        medicationResult,
        logResult,
        unauthorized:
          errorStatus(medicationError) === 401 || errorStatus(logError) === 401,
      };
    }),
  );
  if (!isCurrent()) return emptyResult(preferences, [], [], false);

  const warnings = [...snapshot.warnings];
  const profileData: ProfileMedications[] = [];
  const reconciledProfileIds = snapshot.targets
    .filter(target =>
      !isProfileReminded(preferences, target.profileId, target.canEdit),
    )
    .map(target => target.profileId);
  const revokedProfileIds: number[] = [];

  for (const item of loaded) {
    const { target, medicationResult, logResult, unauthorized } = item;
    if (unauthorized) throw new Error('Reminder sync session expired.');
    if (medicationResult.status === 'rejected' || logResult.status === 'rejected') {
      const medicationStatus =
        medicationResult.status === 'rejected'
          ? errorStatus(medicationResult.reason)
          : null;
      const logStatus =
        logResult.status === 'rejected'
          ? errorStatus(logResult.reason)
          : null;
      if (
        medicationStatus === 403 ||
        medicationStatus === 404 ||
        logStatus === 403 ||
        logStatus === 404
      ) {
        revokedProfileIds.push(target.profileId);
      } else {
        warnings.push(
          `Chưa tải được thuốc hoặc nhật ký của ${target.fullName}; lời nhắc đã biết được giữ lại. Thử lại khi có kết nối.`,
        );
      }
      continue;
    }

    const medicationData = medicationResult.value;
    if (!medicationData.complete) {
      warnings.push(
        `Danh sách thuốc của ${target.fullName} vượt quá ${MAX_MEDICATION_PAGES * 30} mục; lời nhắc đã biết được giữ lại.`,
      );
      continue;
    }
    reconciledProfileIds.push(target.profileId);
    profileData.push({
      profile: {
        profileId: target.profileId,
        familyId: target.familyId,
        fullName: target.fullName,
      },
      medications: medicationData.medications,
      todayLogs: logResult.value as MedicationLog[],
    });
  }

  if (!isCurrent()) return emptyResult(preferences, [], [], false);
  const coverage = planMedicationRemindersWithCoverage(
    profileData,
    options.now ?? Date.now(),
  );
  if (coverage.total > coverage.reminders.length) {
    warnings.push(
      `Thiết bị chỉ lập được ${coverage.reminders.length} trong ${coverage.total} lần nhắc ở đợt này. Mở MediCare để cập nhật sau khi các lần gần nhất đã qua.`,
    );
  }

  if (coverage.reminders.length > 0 && options.askPermission) {
    await requestNotificationPermission().catch(() => false);
  }
  if (!isCurrent()) return emptyResult(preferences, [], [], false);

  const result = await enqueueNativeWrite(async () => {
    if (!isCurrent()) return null;
    return replaceReminderProfiles(coverage.reminders, {
      ownerUserId: userId,
      currentProfileIds: snapshot.targets.map(target => target.profileId),
      reconciledProfileIds: unique([
        ...reconciledProfileIds,
        ...revokedProfileIds,
      ]),
      activeFamilyIds: snapshot.activeFamilyIds,
      completeFamilyIds: snapshot.completeFamilyIds,
      revokedFamilyIds: snapshot.revokedFamilyIds,
    });
  });
  if (!result) return emptyResult(preferences, [], [], false);
  if (result.omitted > 0 && coverage.total <= coverage.reminders.length) {
    warnings.push(
      `Một số lời nhắc đã biết chưa được đặt do giới hạn thiết bị (${result.omitted} lần). Mở MediCare để cập nhật sau khi các lần gần nhất đã qua.`,
    );
  }

  return {
    applied: true,
    scheduled: result.scheduled,
    targets: snapshot.targets,
    preferences,
    warnings: unique(warnings),
  };
}
