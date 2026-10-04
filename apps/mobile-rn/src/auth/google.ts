import {
  GoogleSignin,
  statusCodes,
} from '@react-native-google-signin/google-signin';
import { loginWithGoogle } from '../api/auth';
import { getBackendHealth } from '../api/health';
import type { AuthSession } from '../api/auth';
import { GOOGLE_WEB_CLIENT_ID } from '../config/runtime';
import { assertGoogleConnectivity } from './network';

export class GoogleSignInError extends Error {
  constructor(
    message: string,
    public readonly code: 'CANCELLED' | 'UNAVAILABLE' | 'FAILED',
  ) {
    super(message);
    this.name = 'GoogleSignInError';
  }
}

let isConfigured = false;

function configureGoogleSignIn() {
  if (isConfigured) {
    return;
  }

  GoogleSignin.configure({ webClientId: GOOGLE_WEB_CLIENT_ID });
  isConfigured = true;
}

export async function signInWithGoogle(): Promise<AuthSession> {
  configureGoogleSignIn();
  try {
    const health = await getBackendHealth(2500);
    if (health.status !== 'UP') {
      throw new GoogleSignInError(
        'Không thể kết nối máy chủ. Vui lòng thử lại.',
        'UNAVAILABLE',
      );
    }
    await assertGoogleConnectivity(2500);
    await GoogleSignin.hasPlayServices({ showPlayServicesUpdateDialog: true });
    const result = await GoogleSignin.signIn();
    if (result.type === 'cancelled') {
      throw new GoogleSignInError('Google Sign-In đã bị hủy.', 'CANCELLED');
    }
    if (!result.data.idToken) {
      throw new GoogleSignInError(
        'Google không trả về ID Token hợp lệ.',
        'FAILED',
      );
    }
    return await loginWithGoogle(result.data.idToken);
  } catch (error) {
    if (error instanceof GoogleSignInError) {
      throw error;
    }
    if (error && typeof error === 'object' && 'code' in error) {
      const code = (error as { code?: string }).code;
      if (code === statusCodes.SIGN_IN_CANCELLED) {
        throw new GoogleSignInError('Google Sign-In đã bị hủy.', 'CANCELLED');
      }
      if (code === statusCodes.PLAY_SERVICES_NOT_AVAILABLE) {
        throw new GoogleSignInError(
          'Thiết bị chưa sẵn sàng cho Google Sign-In.',
          'UNAVAILABLE',
        );
      }
    }
    if (error instanceof Error) {
      throw new GoogleSignInError(
        'Không thể kết nối mạng hoặc máy chủ. Vui lòng thử lại.',
        'UNAVAILABLE',
      );
    }
    throw error;
  }
}

export async function signOutGoogle(): Promise<void> {
  configureGoogleSignIn();
  try {
    await GoogleSignin.signOut();
  } catch {
    // Backend/local logout remains authoritative if Google cannot be reached.
  }
}
