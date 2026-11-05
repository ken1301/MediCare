import { requestJson } from './http';

export type UserRole = 'USER' | 'DOCTOR' | 'ADMIN';

export type UserInfo = {
  id?: number;
  email: string;
  fullName?: string;
  role: UserRole;
  phone?: string;
  dateOfBirth?: string;
  gender?: string;
  avatarUrl?: string | null;
};

export type AuthSession = {
  accessToken: string;
  refreshToken: string;
  user: UserInfo;
  profileId?: number | null;
  isProfileComplete?: boolean;
};

export function login(email: string, password: string) {
  return requestJson<AuthSession>('/auth/login', {
    method: 'POST',
    body: { email, password },
  });
}

export function loginWithGoogle(idToken: string) {
  return requestJson<AuthSession>('/auth/google', {
    method: 'POST',
    body: { idToken },
  });
}

export function register(
  email: string,
  password: string,
  fullName: string,
  phoneNumber: string,
) {
  return requestJson<AuthSession>('/auth/register', {
    method: 'POST',
    body: { email, password, fullName, phoneNumber },
  });
}

export function requestPasswordReset(email: string) {
  return requestJson<void>('/auth/forgot-password', {
    method: 'POST',
    body: { email },
  });
}

export function resetPassword(
  email: string,
  otp: string,
  newPassword: string,
  confirmPassword: string,
) {
  return requestJson<void>('/auth/reset-password', {
    method: 'POST',
    body: { email, otp, newPassword, confirmPassword },
  });
}

export function getCurrentUser(accessToken: string) {
  // Session restoration coordinates refresh itself. An implicit 401 recovery
  // here would rotate tokens and let the caller persist its stale copy again.
  return requestJson<UserInfo>('/auth/me', {
    accessToken,
    retryOnUnauthorized: false,
  });
}

export type UpdateCurrentUserRequest = {
  fullName: string;
  phone?: string;
  dateOfBirth?: string | null;
  gender?: string | null;
  avatarUrl?: string | null;
};

export function updateCurrentUser(
  accessToken: string,
  body: UpdateCurrentUserRequest,
) {
  return requestJson<UserInfo>('/auth/me', {
    method: 'PUT',
    accessToken,
    body,
  });
}

export function deleteCurrentUser(accessToken: string, password?: string) {
  return requestJson<void>('/auth/me', {
    method: 'DELETE',
    accessToken,
    body: { confirmation: 'DELETE', password: password || undefined },
  });
}

export function refreshSession(refreshToken: string) {
  return requestJson<AuthSession>('/auth/refresh', {
    method: 'POST',
    body: { refreshToken },
  });
}

export function logout(refreshToken: string) {
  return requestJson<void>('/auth/logout', {
    method: 'POST',
    body: { refreshToken },
  });
}
