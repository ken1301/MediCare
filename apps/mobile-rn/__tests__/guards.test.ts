import type { AuthSession } from '../src/api/auth';
import {
  canAccessProtectedRoute,
  canSeeAiChatEntry,
  resolveRootRoute,
} from '../src/navigation/guards';

const baseSession: AuthSession = {
  accessToken: 'access',
  refreshToken: 'refresh',
  user: { id: 1, email: 'user@example.test', role: 'USER' },
  profileId: 10,
  isProfileComplete: true,
};

describe('navigation guards', () => {
  it('shows the AI Chat entry only for USER accounts', () => {
    expect(canSeeAiChatEntry('USER')).toBe(true);
    expect(canSeeAiChatEntry('DOCTOR')).toBe(false);
    expect(canSeeAiChatEntry('ADMIN')).toBe(false);
  });

  it('keeps onboarding and login distinct for anonymous users', () => {
    expect(resolveRootRoute(null, false)).toBe('onboarding');
    expect(resolveRootRoute(null, true)).toBe('login');
  });

  it('routes admin and incomplete patient sessions to isolated roots', () => {
    expect(
      resolveRootRoute(
        { ...baseSession, user: { ...baseSession.user, role: 'ADMIN' } },
        true,
      ),
    ).toBe('admin');
    expect(
      resolveRootRoute({ ...baseSession, isProfileComplete: false }, true),
    ).toBe('profile-setup');
    expect(
      resolveRootRoute(
        { ...baseSession, user: { ...baseSession.user, role: 'DOCTOR' } },
        true,
      ),
    ).toBe('main');
  });

  it('never grants protected roots to the wrong role', () => {
    expect(canAccessProtectedRoute('USER', 'admin')).toBe(false);
    expect(canAccessProtectedRoute('DOCTOR', 'profile-setup')).toBe(false);
    expect(canAccessProtectedRoute('ADMIN', 'main')).toBe(false);
    expect(canAccessProtectedRoute('DOCTOR', 'main')).toBe(true);
  });

  it('keeps root resolution fail-closed when a role is not allowed', () => {
    const unsupportedSession: AuthSession = {
      ...baseSession,
      user: {
        ...baseSession.user,
        role: 'UNKNOWN' as AuthSession['user']['role'],
      },
    };
    expect(resolveRootRoute(unsupportedSession, true)).toBe('login');
  });
});
