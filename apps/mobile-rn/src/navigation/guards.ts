import type { AuthSession, UserRole } from '../api/auth';

export type RootRoute =
  | 'onboarding'
  | 'login'
  | 'admin'
  | 'profile-setup'
  | 'main';

export type ProtectedRoute = 'main' | 'admin' | 'profile-setup';

export function resolveRootRoute(
  session: AuthSession | null,
  hasCompletedOnboarding: boolean,
): RootRoute {
  if (!session) {
    return hasCompletedOnboarding ? 'login' : 'onboarding';
  }
  if (canAccessProtectedRoute(session.user.role, 'admin')) {
    return 'admin';
  }
  if (
    session.isProfileComplete === false &&
    canAccessProtectedRoute(session.user.role, 'profile-setup')
  ) {
    return 'profile-setup';
  }
  if (canAccessProtectedRoute(session.user.role, 'main')) {
    return 'main';
  }
  return 'login';
}

export function canAccessProtectedRoute(
  role: UserRole,
  route: ProtectedRoute,
): boolean {
  if (route === 'admin') {
    return role === 'ADMIN';
  }
  if (route === 'profile-setup') {
    return role === 'USER';
  }
  return role === 'USER' || role === 'DOCTOR';
}

export function canSeeAiChatEntry(role: UserRole): boolean {
  return role === 'USER';
}
