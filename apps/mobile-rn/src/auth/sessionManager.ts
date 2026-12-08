import {
  getCurrentUser,
  logout as requestLogout,
  refreshSession as requestRefresh,
} from '../api/auth';
import type { AuthSession } from '../api/auth';
import { getMyHealthProfile } from '../api/healthProfile';
import { ApiError } from '../api/http';
import {
  clearCareContext,
  clearSession,
  loadSession,
  saveSession,
} from './session';
import { signOutGoogle } from './google';

let refreshInFlight: Promise<AuthSession | null> | null = null;

/**
 * Refresh tokens are one-time rotating credentials. Sharing this promise
 * prevents two concurrent 401 handlers from replaying the same token.
 */
export function refreshStoredSession(): Promise<AuthSession | null> {
  if (refreshInFlight) {
    return refreshInFlight;
  }

  refreshInFlight = (async () => {
    const current = await loadSession();
    if (!current) {
      return null;
    }

    try {
      const next = await requestRefresh(current.refreshToken);
      await saveSession(next);
      return next;
    } catch (error) {
      if (error instanceof ApiError && [400, 401].includes(error.status)) {
        await clearSession();
        return null;
      }
      throw error;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

/**
 * Rehydrates a stored session without turning a temporary backend outage into
 * an unexpected logout. A 401 triggers the same single-flight refresh path;
 * refresh rejection is the only case that invalidates local credentials.
 */
export async function restoreStoredSession(
  onSessionExpired?: () => void,
): Promise<AuthSession | null> {
  const current = await loadSession();
  if (!current) {
    return null;
  }

  try {
    const user = await getCurrentUser(current.accessToken);
    let next = { ...current, user };
    // Repair sessions saved by builds that only updated completion in memory.
    if (user.role === 'USER' && current.isProfileComplete === false) {
      const profile = await getMyHealthProfile(
        current.accessToken,
        false,
      ).catch(() => null);
      if (profile?.id && profile.dateOfBirth && profile.gender) {
        next = { ...next, profileId: profile.id, isProfileComplete: true };
      }
    }
    await saveSession(next);
    return next;
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401) {
      return current;
    }

    try {
      const refreshed = await refreshStoredSession();
      if (!refreshed) {
        onSessionExpired?.();
      }
      return refreshed;
    } catch (refreshError) {
      if (
        refreshError instanceof ApiError &&
        [400, 401].includes(refreshError.status)
      ) {
        return null;
      }
      return current;
    }
  }
}

export async function persistCompletedProfile(
  user: AuthSession['user'],
  profileId: number,
  details?: Partial<
    Pick<AuthSession['user'], 'fullName' | 'dateOfBirth' | 'gender'>
  >,
) {
  // A 401 during profile save can rotate credentials. Read the stored session
  // after that refresh so the completion update preserves the newest tokens.
  if (refreshInFlight) await refreshInFlight;
  const current = await loadSession();
  if (
    !current ||
    current.user.email !== user.email ||
    (user.id !== undefined && current.user.id !== user.id)
  ) {
    throw new Error('The profile session is no longer active.');
  }

  // The server copies the personal profile onto the account; mirror it here
  // so the account screen shows the same name and birth date right away.
  const next = {
    ...current,
    user: { ...current.user, ...details },
    profileId,
    isProfileComplete: true,
  };
  await saveSession(next);
  return next;
}

export async function logoutStoredSession(): Promise<void> {
  const current = await loadSession();
  try {
    if (current) {
      await requestLogout(current.refreshToken);
    }
  } finally {
    try {
      await signOutGoogle();
    } finally {
      try {
        await clearCareContext();
      } catch {
        // Session tokens must still be cleared if preference storage fails.
      }
      await clearSession();
    }
  }
}
