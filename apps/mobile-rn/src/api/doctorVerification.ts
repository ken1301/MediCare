import { ApiError, requestJson } from './http';
import type { PageResponse } from './notifications';

export type VerificationStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'EXPIRED';

export type DoctorVerification = {
  id: number;
  userId?: number;
  userEmail?: string;
  userFullName?: string;
  certificationNumber: string;
  specialty: string;
  hospitalName: string;
  documentUrl: string | null;
  status: VerificationStatus | string;
  rejectionReason?: string;
  credentialValidUntil?: string | null;
  credentialNoExpiryConfirmed?: boolean;
  createdAt?: string;
  updatedAt?: string;
};

export type VerifiedDoctor = {
  id: number;
  email: string;
  fullName: string;
  avatarUrl?: string | null;
  certificationNumber?: string | null;
  specialty?: string | null;
  hospitalName?: string | null;
  documentUrl?: string | null;
  approvedAt?: string | null;
  credentialValidUntil?: string | null;
  credentialNoExpiryConfirmed?: boolean;
  verifiedScope?: string | null;
};

export type ApproveDoctorVerificationRequest = {
  verifiedScope: string;
  reviewNotes: string;
  credentialValidUntil?: string | null;
  credentialNoExpiryConfirmed: boolean;
  credentialNoExpiryReason?: string | null;
};

export function getPendingDoctorVerifications(
  accessToken: string,
  page = 0,
  size = 30,
) {
  return requestJson<PageResponse<DoctorVerification>>(
    `/admin/doctor-verifications/pending/v2?page=${page}&size=${size}`,
    { accessToken },
  );
}

export function getVerifiedDoctors(accessToken: string, page = 0, size = 30) {
  return requestJson<PageResponse<VerifiedDoctor>>(
    `/admin/doctor-verifications/doctors/v2?page=${page}&size=${size}`,
    { accessToken },
  );
}

export function approveDoctorVerification(
  accessToken: string,
  id: number,
  payload: ApproveDoctorVerificationRequest,
) {
  return requestJson<unknown>(`/admin/doctor-verifications/${id}/approve`, {
    method: 'PATCH',
    accessToken,
    body: payload,
  });
}

export function rejectDoctorVerification(
  accessToken: string,
  id: number,
  rejectionReason: string,
) {
  return requestJson<DoctorVerification>(
    `/admin/doctor-verifications/${id}/reject`,
    { method: 'PATCH', accessToken, body: { rejectionReason } },
  );
}

export function revokeDoctorRights(accessToken: string, userId: number) {
  return requestJson<void>(
    `/admin/doctor-verifications/doctors/${userId}/revoke`,
    { method: 'PATCH', accessToken },
  );
}

export type PickedDocument = {
  uri: string;
  name: string;
  type: string;
};

export type SubmitDoctorVerificationRequest = {
  certificationNumber: string;
  specialty: string;
  hospitalName: string;
  documentUrl: string;
};

type MediaUploadResponse = {
  fileName: string;
  contentType?: string;
  size: number;
  url: string;
};

export async function getMyDoctorVerification(accessToken: string) {
  try {
    return await requestJson<DoctorVerification>('/doctor-verifications/me', {
      accessToken,
    });
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null;
    }
    throw error;
  }
}

export function submitDoctorVerification(
  accessToken: string,
  payload: SubmitDoctorVerificationRequest,
) {
  return requestJson<DoctorVerification>('/doctor-verifications', {
    method: 'POST',
    accessToken,
    body: payload,
  });
}

export function uploadDoctorVerificationDocument(
  accessToken: string,
  document: PickedDocument,
) {
  const form = new FormData();
  form.append('file', {
    uri: document.uri,
    name: document.name,
    type: document.type,
  } as unknown as Blob);
  return requestJson<MediaUploadResponse>(
    '/media/upload?category=doctor-verifications',
    {
      method: 'POST',
      accessToken,
      body: form,
    },
  );
}
