import { requestJson } from './http';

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
