import { NativeModules, Platform } from 'react-native';
import {
  approveDoctorVerification,
  getMyDoctorVerification,
  submitDoctorVerification,
  uploadDoctorVerificationDocument,
} from '../src/api/doctorVerification';
import { pickDoctorVerificationDocument } from '../src/native/documentPicker';

describe('doctor verification RN boundary', () => {
  afterEach(() => {
    jest.restoreAllMocks();
  });

  it('treats a missing verification request as an editable empty state', async () => {
    jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 404,
      text: async () => JSON.stringify({ message: 'Not found' }),
    } as Response);

    await expect(
      getMyDoctorVerification('access-token-test'),
    ).resolves.toBeNull();
  });

  it('submits verification metadata with the authenticated contract', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 201,
      text: async () =>
        JSON.stringify({
          success: true,
          data: {
            id: 7,
            certificationNumber: 'CERT-7',
            specialty: 'Nhi khoa',
            hospitalName: 'MediCare',
            documentUrl: '/media/files/doctor-verifications/7/cert.jpg',
            status: 'PENDING',
          },
        }),
    } as Response);

    await expect(
      submitDoctorVerification('access-token-test', {
        certificationNumber: 'CERT-7',
        specialty: 'Nhi khoa',
        hospitalName: 'MediCare',
        documentUrl: '/media/files/doctor-verifications/7/cert.jpg',
      }),
    ).resolves.toEqual(expect.objectContaining({ id: 7, status: 'PENDING' }));
    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/doctor-verifications'),
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({
          Authorization: 'Bearer access-token-test',
          'Content-Type': 'application/json',
        }),
      }),
    );
  });

  it.each([
    [
      'with explicit no-expiry confirmation and reason',
      {
        verifiedScope: 'Nội khoa',
        reviewNotes: 'Đã rà soát tài liệu',
        credentialValidUntil: null,
        credentialNoExpiryConfirmed: true,
        credentialNoExpiryReason: 'Tài liệu ghi vô thời hạn',
      },
      '{"verifiedScope":"Nội khoa","reviewNotes":"Đã rà soát tài liệu","credentialValidUntil":null,"credentialNoExpiryConfirmed":true,"credentialNoExpiryReason":"Tài liệu ghi vô thời hạn"}',
    ],
    [
      'with an optional credential date',
      {
        verifiedScope: 'Nội khoa',
        reviewNotes: 'Đã rà soát tài liệu',
        credentialValidUntil: '2030-06-15',
        credentialNoExpiryConfirmed: false,
        credentialNoExpiryReason: null,
      },
      '{"verifiedScope":"Nội khoa","reviewNotes":"Đã rà soát tài liệu","credentialValidUntil":"2030-06-15","credentialNoExpiryConfirmed":false,"credentialNoExpiryReason":null}',
    ],
  ])('patches the admin review contract %s', async (_label, payload, body) => {
    const response = {
      id: 42,
      status: 'APPROVED',
      auditMetadata: { reviewedBy: 'admin-1' },
    };
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => JSON.stringify({ success: true, data: response }),
    } as Response);

    await expect(
      approveDoctorVerification('access-token-test', 42, payload),
    ).resolves.toEqual(response);
    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/admin/doctor-verifications/42/approve'),
      expect.objectContaining({
        method: 'PATCH',
        headers: expect.objectContaining({
          Authorization: 'Bearer access-token-test',
          'Content-Type': 'application/json',
        }),
        body,
      }),
    );
  });

  it('uploads a selected document without forcing a multipart content type', async () => {
    const fetchSpy = jest.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      status: 201,
      text: async () =>
        JSON.stringify({ success: true, data: { url: '/media/cert.jpg' } }),
    } as Response);

    await expect(
      uploadDoctorVerificationDocument('access-token-test', {
        uri: 'content://certificate/1',
        name: 'certificate.jpg',
        type: 'image/jpeg',
      }),
    ).resolves.toEqual({ url: '/media/cert.jpg' });

    const request = fetchSpy.mock.calls[0][1] as RequestInit;
    expect(request.headers).toEqual({
      Accept: 'application/json',
      Authorization: 'Bearer access-token-test',
      'X-Correlation-Id': expect.any(String),
    });
    expect(request.body).toBeInstanceOf(FormData);
  });

  it('returns the native picker result and preserves cancellation as null', async () => {
    const originalPlatform = Platform.OS;
    const picker = { pickDocument: jest.fn() };
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: 'android',
    });
    Object.defineProperty(NativeModules, 'MedicareOcrScanner', {
      configurable: true,
      value: picker,
    });
    picker.pickDocument.mockResolvedValue({
      uri: 'content://certificate/2',
      name: 'license.png',
      type: 'image/png',
    });

    await expect(pickDoctorVerificationDocument()).resolves.toEqual(
      expect.objectContaining({ name: 'license.png', type: 'image/png' }),
    );
    expect(picker.pickDocument).toHaveBeenCalledTimes(1);

    picker.pickDocument.mockResolvedValue(null);
    await expect(pickDoctorVerificationDocument()).resolves.toBeNull();
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: originalPlatform,
    });
  });
});
