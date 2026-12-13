import * as Keychain from 'react-native-keychain';
import { AuthSession } from '../src/api/auth';
import {
  prescriptionStore,
  clearCareContext,
  clearSession,
  hasCompletedOnboarding,
  loadCareContext,
  loadSession,
  saveSession,
  saveCareContext,
  SecureStorageError,
} from '../src/auth/session';

const session: AuthSession = {
  accessToken: 'access-token-test',
  refreshToken: 'refresh-token-test',
  user: { email: 'patient@test.local', role: 'USER' },
};

describe('secure session store', () => {
  afterEach(async () => {
    await clearCareContext();
    await clearSession();
    jest.clearAllMocks();
  });

  it('round-trips a valid session through secure storage', async () => {
    await saveSession(session);
    await expect(loadSession()).resolves.toEqual(session);
    expect(Keychain.setGenericPassword).toHaveBeenCalledWith(
      session.user.email,
      JSON.stringify(session),
      expect.objectContaining({
        storage: Keychain.STORAGE_TYPE.AES_GCM_NO_AUTH,
      }),
    );
  });

  it('falls back to encrypted AES-CBC when AES-GCM key generation fails', async () => {
    (Keychain.setGenericPassword as jest.Mock).mockRejectedValueOnce(
      new Error('synthetic AES-GCM key generation failure'),
    );

    await expect(saveSession(session)).resolves.toBeUndefined();

    expect(Keychain.resetGenericPassword).toHaveBeenCalledWith({
      service: 'com.example.medicare.rn.session',
    });
    expect(Keychain.setGenericPassword).toHaveBeenLastCalledWith(
      session.user.email,
      JSON.stringify(session),
      expect.objectContaining({ storage: Keychain.STORAGE_TYPE.AES_CBC }),
    );
  });

  it('fails closed when both encrypted storage implementations fail', async () => {
    (Keychain.setGenericPassword as jest.Mock)
      .mockRejectedValueOnce(new Error('synthetic AES-GCM failure'))
      .mockRejectedValueOnce(new Error('synthetic AES-CBC failure'));

    await expect(saveSession(session)).rejects.toBeInstanceOf(
      SecureStorageError,
    );
  });

  it('returns null when no secure session exists', async () => {
    await expect(loadSession()).resolves.toBeNull();
  });

  it('fails closed when secure session storage is unavailable', async () => {
    (Keychain.getGenericPassword as jest.Mock).mockRejectedValueOnce(
      new Error('synthetic keystore failure'),
    );
    await expect(loadSession()).resolves.toBeNull();
  });

  it('treats onboarding as incomplete when secure storage is unavailable', async () => {
    (Keychain.getGenericPassword as jest.Mock).mockRejectedValueOnce(
      new Error('synthetic keystore failure'),
    );
    await expect(hasCompletedOnboarding()).resolves.toBe(false);
  });

  it('round-trips family/profile IDs in encrypted storage scoped to the user', async () => {
    await saveCareContext(42, { familyId: 7, profileId: 99 });

    await expect(loadCareContext(42)).resolves.toEqual({
      familyId: 7,
      profileId: 99,
    });
    await expect(loadCareContext(43)).resolves.toBeNull();
    expect(Keychain.setGenericPassword).toHaveBeenCalledWith(
      '42',
      JSON.stringify({ familyId: 7, profileId: 99 }),
      expect.objectContaining({
        service: 'com.example.medicare.rn.care-context',
        storage: Keychain.STORAGE_TYPE.AES_GCM_NO_AUTH,
      }),
    );
  });

  it('rejects a profile context without an active family', async () => {
    await expect(
      saveCareContext(42, { familyId: null, profileId: 99 }),
    ).rejects.toThrow('Cannot persist an invalid care context.');
  });
});

it('isolates prescription drafts by account, family, profile and logout generation', async () => {
  const draft = prescriptionStore(1, 3, 7);
  await draft.save('fixture');
  expect(await prescriptionStore(1, 3, 7).load()).toBe('fixture');
  expect(await prescriptionStore(2, 3, 7).load()).toBeUndefined();
  expect(await prescriptionStore(1, 4, 7).load()).toBeUndefined();
  expect(await prescriptionStore(1, 3, 8).load()).toBeUndefined();
  await clearSession();
  await expect(draft.save('late')).rejects.toThrow();
  expect(await prescriptionStore(1, 3, 7).load()).toBeUndefined();
});
