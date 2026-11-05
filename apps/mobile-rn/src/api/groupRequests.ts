import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type GroupCreationRequest = {
  id: number;
  groupType: 'SPECIALTY_PUBLIC' | 'DOCTOR_CLINIC';
  name: string;
  shortDescription: string;
  detailedPurpose: string;
  category: string;
  status: string;
  rejectionReason?: string;
  createdAt?: string;
  reviewedAt?: string;
};

export type GroupCreationInput = Pick<
  GroupCreationRequest,
  'name' | 'shortDescription' | 'detailedPurpose' | 'category' | 'groupType'
> & {
  moderationIntent?: string;
  communityRules?: string;
};

export function getMyGroupRequests(accessToken: string, page = 0) {
  return requestJson<PageResponse<GroupCreationRequest>>(
    `/group-requests/v2/mine?page=${page}&size=20`,
    { accessToken },
  );
}

export function createGroupRequest(
  accessToken: string,
  body: GroupCreationInput,
) {
  return requestJson<GroupCreationRequest>('/group-requests', {
    method: 'POST',
    accessToken,
    body,
  });
}
