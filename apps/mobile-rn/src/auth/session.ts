import * as Keychain from 'react-native-keychain';
import { AuthSession, UserRole } from '../api/auth';

const SESSION_SERVICE = 'com.example.medicare.rn.session';
const ONBOARDING_SERVICE = 'com.example.medicare.rn.onboarding';
const CARE_CONTEXT_SERVICE = 'com.example.medicare.rn.care-context';

export type StoredCareContext = {
  familyId: number | null;
  profileId: number | null;
};

export class SecureStorageError extends Error {
  constructor(message = 'Secure storage is unavailable on this device.') {
    super(message);
    this.name = 'SecureStorageError';
  }
}

async function setEncryptedCredential(
  service: string,
  username: string,
  password: string,
): Promise<void> {
  const options = {
    service,
    accessible: Keychain.ACCESSIBLE.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
  };

  try {
    const result = await Keychain.setGenericPassword(username, password, {
      ...options,
      storage: Keychain.STORAGE_TYPE.AES_GCM_NO_AUTH,
    });
    if (result !== false) {
      return;
    }
  } catch {
    // Some Android OEM keystores fail to generate an AES-GCM key. Retry below
    // with the library's encrypted Android Keystore AES-CBC implementation.
  }

  try {
    await Keychain.resetGenericPassword({ service });
    const fallbackResult = await Keychain.setGenericPassword(
      username,
      password,
      {
        ...options,
        storage: Keychain.STORAGE_TYPE.AES_CBC,
      },
    );
    if (fallbackResult !== false) {
      return;
    }
  } catch {
    // Fail closed: authentication tokens must never fall back to plaintext.
  }

  throw new SecureStorageError();
}

function isUserRole(value: unknown): value is UserRole {
  return value === 'USER' || value === 'DOCTOR' || value === 'ADMIN';
}

function isAuthSession(value: unknown): value is AuthSession {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const session = value as Partial<AuthSession>;
  return Boolean(
    typeof session.accessToken === 'string' &&
      session.accessToken &&
      typeof session.refreshToken === 'string' &&
      session.refreshToken &&
      session.user &&
      typeof session.user.email === 'string' &&
      isUserRole(session.user.role),
  );
}

export async function saveSession(session: AuthSession): Promise<void> {
  if (!isAuthSession(session)) {
    throw new Error('Cannot persist an invalid authentication session.');
  }

  await setEncryptedCredential(
    SESSION_SERVICE,
    session.user.email,
    JSON.stringify(session),
  );
}

export async function loadSession(): Promise<AuthSession | null> {
  let credentials: Keychain.UserCredentials | false;
  try {
    credentials = await Keychain.getGenericPassword({
      service: SESSION_SERVICE,
    });
  } catch {
    return null;
  }
  if (!credentials) {
    return null;
  }

  try {
    const parsed: unknown = JSON.parse(credentials.password);
    return isAuthSession(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

const DRAFT_SERVICE = 'com.example.medicare.rn.pending-ocr';
let draftQueue: Promise<void> = Promise.resolve();
let generation = 0;
type DraftVault = Record<string, { expires: number; value: string }>;
async function readVault(userId: number): Promise<DraftVault> {
  const stored = await Keychain.getGenericPassword({ service: DRAFT_SERVICE });
  if (!stored || stored.username !== String(userId)) return {};
  const contents: DraftVault = JSON.parse(stored.password);
  return Object.fromEntries(
    Object.entries(contents).filter(([, entry]) => entry.expires > Date.now()),
  );
}

// One encrypted vault per signed-in account. Pending writes cannot outlive logout.
export function prescriptionStore(
  userId: number,
  profileId: number,
  familyId?: number | null,
) {
  const scope = [familyId ?? 0, profileId].join('/');
  const sessionGeneration = generation;
  return {
    async load() {
      await draftQueue;
      const vault = await readVault(userId);
      return sessionGeneration === generation ? vault[scope]?.value : undefined;
    },
    save(value: string | null) {
      const work = draftQueue.then(async () => {
        if (sessionGeneration !== generation) throw new SecureStorageError();
        const vault = await readVault(userId);
        if (value) vault[scope] = { expires: Date.now() + 86400000, value };
        else delete vault[scope];
        if (Object.keys(vault).length)
          await setEncryptedCredential(
            DRAFT_SERVICE,
            String(userId),
            JSON.stringify(vault),
          );
        else await Keychain.resetGenericPassword({ service: DRAFT_SERVICE });
      });
      draftQueue = work.catch(() => {});
      return work;
    },
  };
}

export async function clearSession(): Promise<void> {
  generation++;
  const clear = draftQueue.then(async () => {
    await Keychain.resetGenericPassword({ service: DRAFT_SERVICE });
  });
  draftQueue = clear.catch(() => {});
  await Promise.all([
    Keychain.resetGenericPassword({ service: SESSION_SERVICE }),
    clear,
  ]);
}

export async function saveCareContext(
  sessionUserId: number,
  context: StoredCareContext,
): Promise<void> {
  if (
    !Number.isSafeInteger(sessionUserId) ||
    sessionUserId <= 0 ||
    (context.familyId !== null &&
      (!Number.isSafeInteger(context.familyId) || context.familyId <= 0)) ||
    (context.profileId !== null &&
      (!Number.isSafeInteger(context.profileId) || context.profileId <= 0)) ||
    (context.profileId !== null && context.familyId === null)
  ) {
    throw new Error('Cannot persist an invalid care context.');
  }

  await setEncryptedCredential(
    CARE_CONTEXT_SERVICE,
    String(sessionUserId),
    JSON.stringify(context),
  );
}

export async function loadCareContext(
  sessionUserId: number,
): Promise<StoredCareContext | null> {
  let credentials: Keychain.UserCredentials | false;
  try {
    credentials = await Keychain.getGenericPassword({
      service: CARE_CONTEXT_SERVICE,
    });
  } catch {
    return null;
  }
  if (!credentials || credentials.username !== String(sessionUserId)) {
    return null;
  }

  try {
    const value: unknown = JSON.parse(credentials.password);
    if (!value || typeof value !== 'object') return null;
    const context = value as Partial<StoredCareContext>;
    const validFamily =
      context.familyId === null ||
      (Number.isSafeInteger(context.familyId) &&
        (context.familyId as number) > 0);
    const validProfile =
      context.profileId === null ||
      (Number.isSafeInteger(context.profileId) &&
        (context.profileId as number) > 0);
    if (
      !validFamily ||
      !validProfile ||
      (context.profileId !== null && context.familyId === null)
    ) {
      return null;
    }
    return {
      familyId: context.familyId ?? null,
      profileId: context.profileId ?? null,
    };
  } catch {
    return null;
  }
}

export async function clearCareContext(): Promise<void> {
  await Keychain.resetGenericPassword({ service: CARE_CONTEXT_SERVICE });
}

export async function hasCompletedOnboarding(): Promise<boolean> {
  try {
    const credentials = await Keychain.getGenericPassword({
      service: ONBOARDING_SERVICE,
    });
    return Boolean(credentials && credentials.password === 'completed');
  } catch {
    return false;
  }
}

export async function markOnboardingCompleted(): Promise<void> {
  await setEncryptedCredential(ONBOARDING_SERVICE, 'onboarding', 'completed');
}
