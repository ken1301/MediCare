import type { AuthSession } from '../api/auth';
import { getFamilyDetail, getMyFamilies } from '../api/family';
import { getHealthProfileById } from '../api/healthProfile';
import type { StoredCareContext } from '../auth/session';
import {
  selectionFromFamilyMember,
  type SelectedCareProfile,
} from './careProfile';

export type RestoredCareContext = {
  familyId: number | null;
  selectedCareProfile: SelectedCareProfile | null;
};

/** Revalidate local context IDs against current membership and profile access. */
export async function restoreCareContext(
  session: AuthSession,
  stored: StoredCareContext | null,
): Promise<RestoredCareContext> {
  if (!stored?.familyId) {
    return { familyId: null, selectedCareProfile: null };
  }

  const families = await getMyFamilies(session.accessToken);
  if (!families.some(family => family.id === stored.familyId)) {
    return { familyId: null, selectedCareProfile: null };
  }

  if (!stored.profileId || !session.user.id) {
    return { familyId: stored.familyId, selectedCareProfile: null };
  }

  try {
    const detail = await getFamilyDetail(session.accessToken, stored.familyId);
    if (detail.id !== stored.familyId) {
      return { familyId: stored.familyId, selectedCareProfile: null };
    }
    const member = detail.members.find(
      item => item.profileId === stored.profileId,
    );
    const selection = member
      ? selectionFromFamilyMember(
          member,
          stored.familyId,
          session.user.id,
          detail.name,
        )
      : null;
    if (!selection) {
      return { familyId: stored.familyId, selectedCareProfile: null };
    }

    const profile = await getHealthProfileById(
      session.accessToken,
      stored.profileId,
      stored.familyId,
    );
    if (profile.id !== stored.profileId) {
      return { familyId: stored.familyId, selectedCareProfile: null };
    }
    return {
      familyId: stored.familyId,
      selectedCareProfile: {
        ...selection,
        fullName: profile.fullName || selection.fullName,
      },
    };
  } catch {
    // Membership is verified above. On a transient profile read failure, keep
    // the family but fall back to the signed-in user's own profile.
    return { familyId: stored.familyId, selectedCareProfile: null };
  }
}
