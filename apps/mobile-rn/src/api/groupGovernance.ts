import { requestJson } from './http';
import type { PageResponse } from './notifications';
import type { CommunityGroupRole } from './community';

export type GroupMember = {
  userId: number;
  fullName: string;
  email?: string;
  role: CommunityGroupRole;
  active: boolean;
  joinedAt?: string;
};
export type GroupAudit = {
  id: number;
  action: string;
  actorName?: string;
  targetUserName?: string;
  previousRole?: string;
  newRole?: string;
  note?: string;
  createdAt?: string;
};

export function getGroupMembers(
  accessToken: string,
  groupId: number,
  page = 0,
) {
  return requestJson<PageResponse<GroupMember>>(
    `/communities/v2/${groupId}/members?page=${page}&size=30`,
    { accessToken },
  );
}
export function getGroupAudit(accessToken: string, groupId: number, page = 0) {
  return requestJson<PageResponse<GroupAudit>>(
    `/communities/${groupId}/governance-audit-logs/v2?page=${page}&size=30`,
    { accessToken },
  );
}
export function updateGroupRole(
  accessToken: string,
  groupId: number,
  userId: number,
  role: CommunityGroupRole,
  reason: string,
) {
  return requestJson<GroupMember>(
    `/communities/${groupId}/members/${userId}/role`,
    { method: 'PATCH', accessToken, body: { role, reason } },
  );
}
export function removeGroupMember(
  accessToken: string,
  groupId: number,
  userId: number,
  reason: string,
) {
  return requestJson<void>(
    `/communities/${groupId}/members/${userId}?reason=${encodeURIComponent(
      reason,
    )}`,
    { method: 'DELETE', accessToken },
  );
}
export function leaveGroup(accessToken: string, groupId: number) {
  return requestJson<void>(`/communities/${groupId}/leave`, {
    method: 'POST',
    accessToken,
  });
}
