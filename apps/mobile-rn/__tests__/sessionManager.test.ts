jest.mock('../src/api/auth', () => ({
  getCurrentUser: jest.fn(),
  logout: jest.fn(),
  refreshSession: jest.fn(),
}));

jest.mock('../src/auth/google', () => ({ signOutGoogle: jest.fn() }));

import { getCurrentUser, logout, refreshSession } from '../src/api/auth';
import type { AuthSession } from '../src/api/auth';
import {
  logoutStoredSession,
  refreshStoredSession,
  restoreStoredSession,
} from '../src/auth/sessionManager';
import {
  clearCareContext,
  clearSession,
  loadCareContext,
  loadSession,
  saveCareContext,
  saveSession,
} from '../src/auth/session';
import { ApiError } from '../src/api/http';
import { signOutGoogle } from '../src/auth/google';

const currentSession: AuthSession = {
  accessToken: 'access-token-test',
  refreshToken: 'refresh-token-test',
  user: { id: 42, email: 'patient@test.local', role: 'USER' },
};

const nextSession: AuthSession = {
  ...currentSession,
  accessToken: 'next-access-token-test',
  refreshToken: 'next-refresh-token-test',
};

describe('session refresh coordinator', () => {
  afterEach(async () => {
    await clearCareContext();
    await clearSession();
    jest.clearAllMocks();
  });

  it('shares one refresh request when concurrent callers arrive', async () => {
    await saveSession(currentSession);
    (refreshSession as jest.Mock).mockResolvedValue(nextSession);

    const [first, second] = await Promise.all([
      refreshStoredSession(),
      refreshStoredSession(),
    ]);

    expect(first).toEqual(nextSession);
    expect(second).toEqual(nextSession);
    expect(refreshSession).toHaveBeenCalledTimes(1);
  });

  it('refreshes an expired access token during session restore', async () => {
    await saveSession(currentSession);
    (getCurrentUser as jest.Mock).mockRejectedValue(
      new ApiError('Expired', 401, '/auth/me'),
    );
    (refreshSession as jest.Mock).mockResolvedValue(nextSession);

    await expect(restoreStoredSession()).resolves.toEqual(nextSession);
    expect(getCurrentUser).toHaveBeenCalledWith(currentSession.accessToken);
    expect(refreshSession).toHaveBeenCalledWith(currentSession.refreshToken);
  });

  it('notifies the app when the stored refresh session is revoked', async () => {
    await saveSession(currentSession);
    (getCurrentUser as jest.Mock).mockRejectedValue(
      new ApiError('Expired', 401, '/auth/me'),
    );
    (refreshSession as jest.Mock).mockRejectedValue(
      new ApiError('Refresh revoked', 400, '/auth/refresh'),
    );
    const onSessionExpired = jest.fn();

    await expect(restoreStoredSession(onSessionExpired)).resolves.toBeNull();
    expect(onSessionExpired).toHaveBeenCalledTimes(1);
  });

  it('clears the session and saved care context if remote logout fails', async () => {
    await saveSession(currentSession);
    await saveCareContext(42, { familyId: 7, profileId: 99 });
    (logout as jest.Mock).mockRejectedValue(new Error('network unavailable'));
    (signOutGoogle as jest.Mock).mockResolvedValue(undefined);

    await expect(logoutStoredSession()).rejects.toThrow('network unavailable');

    await expect(loadSession()).resolves.toBeNull();
    await expect(loadCareContext(42)).resolves.toBeNull();
    expect(signOutGoogle).toHaveBeenCalledTimes(1);
  });
});
