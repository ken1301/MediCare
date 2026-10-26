import type { AuthSession } from '../api/auth';
import type { FamilyMember } from '../api/family';

export type SelectedCareProfile = {
  profileId: number;
  fullName: string;
  familyName?: string;
  canEdit: boolean;
  familyId: number;
  sessionUserId: number;
};

export type CareProfileContext = {
  profileId?: number | null;
  fullName: string;
  familyName?: string;
  canEdit: boolean;
};

/** A selection must be bound to the current signed-in user and family. */
export function resolveCareProfile(
  session: AuthSession,
  activeFamilyId: number | null,
  selected: SelectedCareProfile | null,
): CareProfileContext {
  if (
    selected &&
    activeFamilyId === selected.familyId &&
    session.user.id === selected.sessionUserId
  ) {
    return {
      profileId: selected.profileId,
      fullName: selected.fullName,
      ...(selected.familyName ? { familyName: selected.familyName } : {}),
      canEdit: selected.canEdit,
    };
  }
  return {
    profileId: session.profileId,
    fullName: session.user.fullName?.trim() || session.user.email,
    canEdit: true,
  };
}

/** Only member rows with a server-authorized profileId can become care context. */
export function selectionFromFamilyMember(
  member: FamilyMember,
  familyId: number,
  sessionUserId: number,
  familyName?: string,
): SelectedCareProfile | null {
  if (!member.profileId || member.profileId <= 0 || familyId <= 0) return null;
  return {
    profileId: member.profileId,
    fullName: member.fullName.trim(),
    ...(familyName?.trim() ? { familyName: familyName.trim() } : {}),
    canEdit: member.isEditable === true,
    familyId,
    sessionUserId,
  };
}
