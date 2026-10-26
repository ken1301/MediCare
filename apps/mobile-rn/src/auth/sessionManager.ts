import {
  getCurrentUser,
  logout as requestLogout,
  refreshSession as requestRefresh,
} from '../api/auth';
import type { AuthSession } from '../api/auth';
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
    const next = { ...current, user };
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
