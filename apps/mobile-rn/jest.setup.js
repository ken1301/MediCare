/* global jest */

const mockStoredCredentialsByService = new Map();

jest.mock('react-native-keychain', () => ({
  ACCESSIBLE: {
    WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'AccessibleWhenUnlockedThisDeviceOnly',
  },
  STORAGE_TYPE: {
    AES_CBC: 'KeystoreAESCBC',
    AES_GCM_NO_AUTH: 'KeystoreAESGCM_NoAuth',
  },
  setGenericPassword: jest.fn(async (username, password, options = {}) => {
    mockStoredCredentialsByService.set(options.service || 'default', {
      username,
      password,
    });
    return { service: 'test', storage: 'test' };
  }),
  getGenericPassword: jest.fn(async (options = {}) =>
    mockStoredCredentialsByService.get(options.service || 'default') || false,
  ),
  resetGenericPassword: jest.fn(async (options = {}) => {
    if (options.service) {
      mockStoredCredentialsByService.delete(options.service);
    } else {
      mockStoredCredentialsByService.clear();
    }
    return true;
  }),
}));

jest.mock('@react-native-google-signin/google-signin', () => ({
  GoogleSignin: {
    configure: jest.fn(),
    hasPlayServices: jest.fn(async () => true),
    signIn: jest.fn(async () => ({ type: 'cancelled', data: null })),
    signOut: jest.fn(async () => null),
  },
  statusCodes: {
    SIGN_IN_CANCELLED: 'SIGN_IN_CANCELLED',
    IN_PROGRESS: 'IN_PROGRESS',
    PLAY_SERVICES_NOT_AVAILABLE: 'PLAY_SERVICES_NOT_AVAILABLE',
    SIGN_IN_REQUIRED: 'SIGN_IN_REQUIRED',
  },
}));
