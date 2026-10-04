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

export function getMyHealthProfile(accessToken: string) {
  return requestJson<HealthProfile>('/health-profiles/me', { accessToken });
}

export function updateHealthProfile(
  accessToken: string,
  profileId: number,
  payload: HealthProfileUpdateRequest,
) {
  return requestJson<HealthProfile>(`/health-profiles/${profileId}/full`, {
    method: 'PUT',
    accessToken,
    body: payload,
  });
}
