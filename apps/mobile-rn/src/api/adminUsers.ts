import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type AdminUserStatus = 'ACTIVE' | 'BANNED';
export type AdminManagedRole = 'USER' | 'ADMIN';

export type AdminUserSummary = {
  id: number;
  email: string;
  fullName?: string | null;
  role: 'USER' | 'DOCTOR' | 'ADMIN' | string;
  status: AdminUserStatus | string;
};

export type AdminUserAuditLog = {
  id: number;
  action: string;
  actorId?: number | null;
  actorName?: string | null;
  targetUserId?: number | null;
  targetUserName?: string | null;
  targetUserEmail?: string | null;
  previousRole?: string | null;
  newRole?: string | null;
  previousStatus?: string | null;
  newStatus?: string | null;
  reason?: string | null;
  createdAt?: string | null;
};

export type AdminUserStatusUpdateResponse = {
  id: number;
  status: AdminUserStatus | string;
};

export type AdminUserRoleUpdateResponse = {
  id: number;
  role: AdminManagedRole | string;
};

function requiredReason(reason: string) {
  const normalized = reason.trim();
  if (!normalized) {
    throw new Error('Lý do thao tác không được để trống.');
  }
  return normalized;
}

export function getAdminUsers(
  accessToken: string,
  page = 0,
  size = 20,
  search = '',
) {
  const normalizedSearch = search.trim();
  const searchQuery = normalizedSearch
    ? `&search=${encodeURIComponent(normalizedSearch)}`
    : '';
  return requestJson<PageResponse<AdminUserSummary>>(
    `/admin/users?page=${page}&size=${size}${searchQuery}`,
    { accessToken },
  );
}

export function getAdminUserAuditLogs(
  accessToken: string,
  page = 0,
  size = 30,
) {
  return requestJson<PageResponse<AdminUserAuditLog>>(
    `/admin/user-audit-logs/v2?page=${page}&size=${size}`,
    { accessToken },
  );
}

export function updateAdminUserStatus(
  accessToken: string,
  userId: number,
  status: AdminUserStatus,
  reason: string,
) {
  return requestJson<AdminUserStatusUpdateResponse>(
    `/admin/users/${userId}/status`,
    {
      method: 'PATCH',
      accessToken,
      body: { status, reason: requiredReason(reason) },
    },
  );
}

export function updateAdminUserRole(
  accessToken: string,
  userId: number,
  role: AdminManagedRole,
  reason: string,
) {
  return requestJson<AdminUserRoleUpdateResponse>(
    `/admin/users/${userId}/role`,
    {
      method: 'PATCH',
      accessToken,
      body: { role, reason: requiredReason(reason) },
    },
  );
}
