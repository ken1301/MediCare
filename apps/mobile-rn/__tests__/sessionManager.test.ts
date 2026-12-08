jest.mock('../src/api/auth', () => ({
  getCurrentUser: jest.fn(),
  logout: jest.fn(),
  refreshSession: jest.fn(),
}));

jest.mock('../src/auth/google', () => ({ signOutGoogle: jest.fn() }));
jest.mock('../src/api/healthProfile', () => ({
  getMyHealthProfile: jest.fn(),
}));

import { getCurrentUser, logout, refreshSession } from '../src/api/auth';
import type { AuthSession } from '../src/api/auth';
import { getMyHealthProfile } from '../src/api/healthProfile';
import {
  logoutStoredSession,
  persistCompletedProfile,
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

  it('stores profile completion without reverting rotated credentials', async () => {
    await saveSession(currentSession);
    (refreshSession as jest.Mock).mockResolvedValue(nextSession);
    const refresh = refreshStoredSession();

    await expect(
      persistCompletedProfile(currentSession.user, 7),
    ).resolves.toEqual({
      ...nextSession,
      profileId: 7,
      isProfileComplete: true,
    });
    await refresh;
    await expect(loadSession()).resolves.toMatchObject({
      refreshToken: nextSession.refreshToken,
      profileId: 7,
      isProfileComplete: true,
    });
  });

  it('copies the completed profile details onto the stored account', async () => {
    await saveSession(currentSession);

    const updated = await persistCompletedProfile(currentSession.user, 7, {
      dateOfBirth: '2000-01-02',
      gender: 'MALE',
    });

    expect(updated.user).toMatchObject({
      email: currentSession.user.email,
      dateOfBirth: '2000-01-02',
      gender: 'MALE',
    });
    await expect(loadSession()).resolves.toMatchObject({
      user: { dateOfBirth: '2000-01-02' },
    });
  });

  it('repairs a stale incomplete session only if the personal profile is complete', async () => {
    const staleSession = {
      ...currentSession,
      profileId: 7,
      isProfileComplete: false,
    };
    await saveSession(staleSession);
    (getCurrentUser as jest.Mock).mockResolvedValue(currentSession.user);
    (getMyHealthProfile as jest.Mock)
      .mockResolvedValueOnce({ id: 7, dateOfBirth: null, gender: 'OTHER' })
      .mockResolvedValueOnce({
        id: 7,
        dateOfBirth: '2000-01-02',
        gender: 'OTHER',
      });

    await expect(restoreStoredSession()).resolves.toEqual(staleSession);
    await expect(restoreStoredSession()).resolves.toMatchObject({
      profileId: 7,
      isProfileComplete: true,
    });
    expect(getMyHealthProfile).toHaveBeenCalledWith(
      currentSession.accessToken,
      false,
    );
    await expect(loadSession()).resolves.toMatchObject({
      isProfileComplete: true,
    });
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
