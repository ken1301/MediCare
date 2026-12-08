import { requestJson } from './http';
import type { PageResponse } from './notifications';
import { normalizeGroupPage, type CommunityGroup } from './community';

export type GroupCreationRequest = {
  id: number;
  requesterId: number;
  name: string;
  shortDescription?: string;
  detailedPurpose?: string;
  category?: string;
  groupType?: string;
  status: string;
  rejectionReason?: string;
  reviewerId?: number;
  reviewedAt?: string;
  createdAt?: string;
};

export function getAdminGroupRequests(
  accessToken: string,
  page = 0,
  status?: 'PENDING',
  size = 30,
) {
  return requestJson<PageResponse<GroupCreationRequest>>(
    `/admin/group-requests/v2?page=${page}&size=${size}${
      status ? `&status=${status}` : ''
    }`,
    { accessToken },
  );
}

export function approveAdminGroupRequest(accessToken: string, id: number) {
  return requestJson<void>(`/admin/group-requests/${id}/approve`, {
    accessToken,
    method: 'POST',
  });
}

export function rejectAdminGroupRequest(
  accessToken: string,
  id: number,
  reason: string,
) {
  return requestJson<void>(
    `/admin/group-requests/${id}/reject?reason=${encodeURIComponent(reason)}`,
    { accessToken, method: 'POST' },
  );
}

export function getGroupsForAdmin(accessToken: string, page = 0) {
  return requestJson<PageResponse<CommunityGroup>>(
    `/communities/v2?page=${page}&size=30`,
    { accessToken },
  ).then(normalizeGroupPage);
}

export function setAdminGroupFrozen(
  accessToken: string,
  groupId: number,
  frozen: boolean,
  reason: string,
) {
  return requestJson<void>(
    `/admin/groups/${groupId}/${
      frozen ? 'freeze' : 'unfreeze'
    }?reason=${encodeURIComponent(reason)}`,
    { accessToken, method: 'POST' },
  );
}
