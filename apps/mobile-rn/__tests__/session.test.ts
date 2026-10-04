import * as Keychain from 'react-native-keychain';
import { AuthSession } from '../src/api/auth';
import {
  clearSession,
  hasCompletedOnboarding,
  loadSession,
  saveSession,
  SecureStorageError,
} from '../src/auth/session';

const session: AuthSession = {
  accessToken: 'access-token-test',
  refreshToken: 'refresh-token-test',
  user: { email: 'patient@test.local', role: 'USER' },
};

describe('secure session store', () => {
  afterEach(async () => {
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
});
