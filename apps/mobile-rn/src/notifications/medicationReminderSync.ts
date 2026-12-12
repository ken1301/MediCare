import type { AuthSession } from '../api/auth';
import { getFamilyDetail, getMyFamilies } from '../api/family';
import {
  getMedications,
  getTodayMedicationLogs,
  type Medication,
  type MedicationLog,
} from '../api/medication';
import {
  cancelAllReminders,
  loadReminderPreferences,
  remindersSupported,
  requestNotificationPermission,
  scheduleReminders,
} from '../native/medicationReminders';
import {
  isProfileReminded,
  parseReminderPreferences,
  planMedicationReminders,
  type ProfileMedications,
  type ReminderPreferences,
} from './medicationReminderPlan';

export type ReminderTarget = {
  profileId: number;
  familyId: number | null;
  fullName: string;
  familyName?: string;
  canEdit: boolean;
};

/** Profiles the user can reach: their own, plus every member profile of their families. */
export async function loadReminderTargets(
  session: AuthSession,
): Promise<ReminderTarget[]> {
  const families = await getMyFamilies(session.accessToken);
  const details = await Promise.all(
    families.map(family =>
      getFamilyDetail(session.accessToken, family.id).catch(() => null),
    ),
  );
  const targets = new Map<number, ReminderTarget>();
  families.forEach((family, index) => {
    for (const member of details[index]?.members ?? []) {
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
  });
  const ownId = session.profileId;
  if (ownId && ownId > 0 && !targets.has(ownId)) {
    targets.set(ownId, {
      profileId: ownId,
      familyId: null,
      fullName: session.user.fullName?.trim() || 'Bạn',
      canEdit: true,
    });
  }
  return [...targets.values()];
}

async function loadAllMedications(
  session: AuthSession,
  target: ReminderTarget,
): Promise<Medication[]> {
  const medications: Medication[] = [];
  for (let page = 0; page < 5; page += 1) {
    const result = await getMedications(
      session.accessToken,
      target.profileId,
      target.familyId,
      page,
    );
    medications.push(...result.content);
    if (result.last !== false || result.content.length === 0) break;
  }
  return medications;
}

export async function getReminderPreferences(userId: number) {
  return parseReminderPreferences(await loadReminderPreferences(userId));
}

export type ReminderSyncResult = {
  scheduled: number;
  targets: ReminderTarget[];
  preferences: ReminderPreferences;
};

/**
 * Rebuilds every local alarm from the server's current schedules. A profile that fails to load
 * is skipped rather than failing the whole sync.
 */
export async function syncMedicationReminders(
  session: AuthSession,
  options: { askPermission?: boolean; now?: number } = {},
): Promise<ReminderSyncResult> {
  const userId = session.user.id;
  const preferences = userId
    ? await getReminderPreferences(userId)
    : parseReminderPreferences(null);
  if (!userId || !remindersSupported()) {
    return { scheduled: 0, targets: [], preferences };
  }
  const targets = await loadReminderTargets(session);
  const chosen = targets.filter(target =>
    isProfileReminded(preferences, target.profileId, target.canEdit),
  );
  const loaded = await Promise.all(
    chosen.map(async (target): Promise<ProfileMedications | null> => {
      try {
        const [medications, todayLogs] = await Promise.all([
          loadAllMedications(session, target),
          getTodayMedicationLogs(
            session.accessToken,
            target.profileId,
            target.familyId,
          ).catch((): MedicationLog[] => []),
        ]);
        return {
          profile: {
            profileId: target.profileId,
            familyId: target.familyId,
            fullName: target.fullName,
          },
          medications,
          todayLogs,
        };
      } catch {
        return null;
      }
    }),
  );
  const plan = planMedicationReminders(
    loaded.filter((item): item is ProfileMedications => item !== null),
    options.now ?? Date.now(),
  );
  if (plan.length > 0 && options.askPermission) {
    await requestNotificationPermission().catch(() => false);
  }
  const scheduled = plan.length > 0 ? await scheduleReminders(plan) : 0;
  if (plan.length === 0) await cancelAllReminders();
  return { scheduled, targets, preferences };
}
