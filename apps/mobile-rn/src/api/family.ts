import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type FamilySummary = {
  id: number;
  name: string;
  memberCount: number;
  myRole: string;
  ownerName?: string;
};

export type FamilyMember = {
  // Dependent child profiles are not login memberships and have no member ID.
  id?: number | null;
  profileId?: number;
  user?: { id?: number; email?: string } | null;
  fullName: string;
  avatarUrl?: string;
  role: string;
  isChild?: boolean;
  isEditable?: boolean;
};

export type FamilyDetail = {
  id: number;
  name: string;
  ownerId?: number;
  members: FamilyMember[];
};

export type FamilyRole =
  | 'OWNER'
  | 'ADMIN'
  | 'MEMBER'
  | 'FATHER'
  | 'MOTHER'
  | 'OLDER_BROTHER'
  | 'OLDER_SISTER'
  | 'YOUNGER'
  | 'OTHER';

export type FamilyInvitation = {
  inviteId: number;
  familyId: number;
  name: string;
  senderEmail?: string;
  role?: FamilyRole;
  status: string;
  createdAt: string;
  expiresAt?: string;
  receiverEmail?: string;
};

export type FamilyJoinCode = {
  id: number;
  name: string;
  joinCode: string;
  joinLink?: string;
  qrCodeBase64?: string;
  expiresAt?: string;
};

export function getMyFamilies(accessToken: string) {
  return requestJson<FamilySummary[]>('/families/my-list', { accessToken });
}

export function getFamilyDetail(accessToken: string, id: number) {
  return requestJson<FamilyDetail>(`/families/${id}`, { accessToken });
}

export function createFamily(accessToken: string, name: string) {
  return requestJson<FamilySummary>('/families', {
    method: 'POST',
    accessToken,
    body: { name },
  });
}

export function joinFamilyByCode(
  accessToken: string,
  joinCode: string,
  role: FamilyRole = 'MEMBER',
) {
  return requestJson<FamilyDetail>('/families/join-by-code', {
    method: 'POST',
    accessToken,
    body: { joinCode, role },
  });
}

export function getReceivedInvitations(accessToken: string) {
  return requestJson<FamilyInvitation[]>('/invitations/received', {
    accessToken,
  });
}

export function handleFamilyInvitation(
  accessToken: string,
  invitationId: number,
  status: 'ACCEPTED' | 'REJECTED',
) {
  return requestJson<void>(`/invitations/${invitationId}`, {
    method: 'PUT',
    accessToken,
    body: { status },
  });
}

export function inviteFamilyMember(
  accessToken: string,
  familyId: number,
  email: string,
  role: FamilyRole = 'MEMBER',
) {
  return requestJson<void>(`/families/${familyId}/invitations`, {
    method: 'POST',
    accessToken,
    familyId,
    body: { email, role },
  });
}

export function getSentFamilyInvitations(accessToken: string, page = 0) {
  return requestJson<PageResponse<FamilyInvitation>>(
    `/invitations/sent/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export function cancelFamilyInvitation(
  accessToken: string,
  familyId: number,
  invitationId: number,
) {
  return requestJson<void>(
    `/families/${familyId}/invitations/${invitationId}`,
    { method: 'DELETE', accessToken, familyId },
  );
}

export function updateFamilyMemberRole(
  accessToken: string,
  familyId: number,
  memberId: number,
  role: FamilyRole,
) {
  return requestJson<void>(`/families/${familyId}/members/${memberId}/role`, {
    method: 'PUT',
    accessToken,
    familyId,
    body: { role },
  });
}

export function removeFamilyMember(
  accessToken: string,
  familyId: number,
  memberId: number,
) {
  return requestJson<void>(`/families/${familyId}/members/${memberId}`, {
    method: 'DELETE',
    accessToken,
    familyId,
  });
}

export function leaveFamily(accessToken: string, familyId: number) {
  return requestJson<void>(`/families/${familyId}/members/me`, {
    method: 'DELETE',
    accessToken,
    familyId,
  });
}

export function transferFamilyOwnership(
  accessToken: string,
  familyId: number,
  targetMemberId: number,
) {
  return requestJson<void>(`/families/${familyId}/ownership/transfer`, {
    method: 'POST',
    accessToken,
    familyId,
    body: { targetMemberId },
  });
}

export function getFamilyJoinCode(accessToken: string, familyId: number) {
  return requestJson<FamilyJoinCode>('/families/join-code', {
    accessToken,
    familyId,
  });
}

export function rotateFamilyJoinCode(accessToken: string, familyId: number) {
  return requestJson<FamilyJoinCode>('/families/join-code/rotate', {
    method: 'POST',
    accessToken,
    familyId,
  });
}

export function joinFamilyByQr(
  accessToken: string,
  image: { uri: string; name: string; type: string },
) {
  const form = new FormData();
  form.append('image', {
    uri: image.uri,
    name: image.name,
    type: image.type,
  } as unknown as Blob);
  return requestJson<FamilyDetail>('/families/join-by-qr', {
    method: 'POST',
    accessToken,
    body: form,
  });
}
