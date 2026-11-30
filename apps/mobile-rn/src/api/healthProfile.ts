import { requestJson } from './http';

export type HealthProfileGender = 'MALE' | 'FEMALE' | 'OTHER';

export type HealthProfile = {
  id?: number;
  userId?: number;
  fullName: string;
  dateOfBirth: string;
  gender: HealthProfileGender;
  relationship?: string;
  bloodType?: string;
  allergies?: string;
  chronicDiseases?: string;
  emergencyContactName?: string;
  emergencyContactPhone?: string;
  notes?: string;
  height?: number;
  weight?: number;
  avatarUrl?: string;
};

export type HealthProfileCreateRequest = {
  fullName: string;
  dateOfBirth: string;
  gender: HealthProfileGender;
  relationship?: string;
  bloodType?: string;
};

export type HealthProfileUpdateRequest = {
  fullName: string;
  dateOfBirth: string;
  gender: HealthProfileGender;
  relationship?: string;
  notes?: string;
  avatarUrl?: string;
  isChild?: boolean;
  height?: number;
  weight?: number;
  bloodType?: string;
  allergies?: string;
  chronicDiseases?: string;
  emergencyContactName?: string;
  emergencyContactPhone?: string;
};

export function createMyHealthProfile(
  accessToken: string,
  payload: HealthProfileCreateRequest,
) {
  return requestJson<HealthProfile>('/health-profiles', {
    method: 'POST',
    accessToken,
    body: payload,
  });
}

export function createDependentHealthProfile(
  accessToken: string,
  familyId: number,
  payload: {
    fullName: string;
    dateOfBirth: string;
    gender: HealthProfileGender;
    relationship: string;
  },
) {
  return requestJson<HealthProfile>('/profiles/dependents', {
    method: 'POST',
    accessToken,
    familyId,
    body: { familyId, ...payload },
  });
}

export function getMyHealthProfile(
  accessToken: string,
  retryOnUnauthorized = true,
) {
  return requestJson<HealthProfile>('/health-profiles/me', {
    accessToken,
    retryOnUnauthorized,
  });
}

export function getHealthProfileById(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
) {
  return requestJson<HealthProfile>(`/health-profiles/${profileId}`, {
    accessToken,
    familyId,
  });
}

export function updateHealthProfile(
  accessToken: string,
  profileId: number,
  payload: HealthProfileUpdateRequest,
  familyId?: number | null,
) {
  return requestJson<HealthProfile>(`/health-profiles/${profileId}/full`, {
    method: 'PUT',
    accessToken,
    body: payload,
    familyId,
  });
}
