jest.mock('../src/api/auth', () => ({
  loginWithGoogle: jest.fn(),
}));

import { GoogleSignin } from '@react-native-google-signin/google-signin';
import { loginWithGoogle } from '../src/api/auth';
import { getBackendHealth } from '../src/api/health';
import { GoogleSignInError, signInWithGoogle } from '../src/auth/google';
import { assertGoogleConnectivity } from '../src/auth/network';

jest.mock('../src/api/health', () => ({
  getBackendHealth: jest.fn(),
}));

jest.mock('../src/auth/network', () => ({
  assertGoogleConnectivity: jest.fn(),
}));

describe('Google Sign-In bridge', () => {
  beforeEach(() => {
    (getBackendHealth as jest.Mock).mockResolvedValue({ status: 'UP' });
    (assertGoogleConnectivity as jest.Mock).mockResolvedValue(undefined);
  });

  afterEach(() => {
    jest.clearAllMocks();
  });

  it('sends only the native ID token to the backend contract', async () => {
    (GoogleSignin.signIn as jest.Mock).mockResolvedValueOnce({
      type: 'success',
      data: { idToken: 'google-id-token-test' },
    });
    (loginWithGoogle as jest.Mock).mockResolvedValueOnce({
      accessToken: 'access-token-test',
      refreshToken: 'refresh-token-test',
      user: { email: 'google@test.local', role: 'USER' },
    });

    await expect(signInWithGoogle()).resolves.toEqual(
      expect.objectContaining({ accessToken: 'access-token-test' }),
    );
    expect(getBackendHealth).toHaveBeenCalledWith(2500);
    expect(assertGoogleConnectivity).toHaveBeenCalledWith(2500);
    expect(loginWithGoogle).toHaveBeenCalledWith('google-id-token-test');
  });

  it('maps user cancellation to a safe typed error', async () => {
    (GoogleSignin.signIn as jest.Mock).mockResolvedValueOnce({
      type: 'cancelled',
      data: null,
    });

    await expect(signInWithGoogle()).rejects.toEqual(
      new GoogleSignInError('Google Sign-In đã bị hủy.', 'CANCELLED'),
    );
  });

  it('fails before opening the provider when the backend is unreachable', async () => {
    (getBackendHealth as jest.Mock).mockRejectedValueOnce(new Error('offline'));

    await expect(signInWithGoogle()).rejects.toEqual(
      new GoogleSignInError(
        'Không thể kết nối mạng hoặc máy chủ. Vui lòng thử lại.',
        'UNAVAILABLE',
      ),
    );
    expect(GoogleSignin.signIn).not.toHaveBeenCalled();
  });

  it('fails before opening the provider when Google connectivity is unavailable', async () => {
    (assertGoogleConnectivity as jest.Mock).mockRejectedValueOnce(
      new Error('offline'),
    );

    await expect(signInWithGoogle()).rejects.toEqual(
      new GoogleSignInError(
        'Không thể kết nối mạng hoặc máy chủ. Vui lòng thử lại.',
        'UNAVAILABLE',
      ),
    );
    expect(GoogleSignin.signIn).not.toHaveBeenCalled();
  });
});
