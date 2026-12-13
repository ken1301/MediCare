import { useEffect, useRef } from 'react';
import { AppState } from 'react-native';
import type { AuthSession } from '../api/auth';
import {
  consumeLaunchReminder,
  remindersSupported,
  onReminderOpened,
  type OpenedReminder,
} from '../native/medicationReminders';
import {
  clearMedicationReminderPlan,
  invalidateReminderSyncs,
  syncMedicationReminders,
} from './medicationReminderSync';
import { subscribeReminderSync } from './reminderSyncSignal';

const SYNC_DELAY_MS = 800;

function remindsFor(session: AuthSession | null): session is AuthSession {
  return Boolean(session?.user.id && session.user.role !== 'ADMIN');
}

/**
 * Keeps the local medication alarms in step with the signed-in user: rebuilt on sign-in, when
 * the app comes back to the foreground and after any schedule change; removed on sign-out.
 */
export function useMedicationReminders(
  session: AuthSession | null,
  isSessionLoading: boolean,
  onOpen: (reminder: OpenedReminder) => void,
) {
  const sessionRef = useRef(session);
  sessionRef.current = session;
  const onOpenRef = useRef(onOpen);
  onOpenRef.current = onOpen;
  const pendingOpen = useRef<OpenedReminder | null>(null);
  const userId = remindsFor(session) ? session.user.id ?? null : null;

  useEffect(() => {
    if (isSessionLoading || !remindersSupported()) return;
    if (userId === null) {
      // Signed out (or an admin): no one's medicines stay on this phone.
      clearMedicationReminderPlan().catch(() => {});
      return;
    }
    let active = true;
    let timer: ReturnType<typeof setTimeout> | null = null;
    let running = false;
    let again = false;
    let askPermission = true;

    const run = async () => {
      const current = sessionRef.current;
      if (!remindsFor(current) || current.user.id !== userId) return;
      if (running) {
        again = true;
        return;
      }
      running = true;
      try {
        await syncMedicationReminders(current, {
          askPermission,
          isCurrent: () => {
            const latest = sessionRef.current;
            return active && remindsFor(latest) && latest.user.id === userId;
          },
        });
        askPermission = false;
      } catch {
        // Offline or expired: keep the alarms already set and retry next time.
      } finally {
        running = false;
        if (again) {
          again = false;
          schedule();
        }
      }
    };
    const schedule = () => {
      if (timer) clearTimeout(timer);
      timer = setTimeout(run, SYNC_DELAY_MS);
    };

    schedule();
    const unsubscribe = subscribeReminderSync(schedule);
    const appState = AppState.addEventListener('change', state => {
      if (state === 'active') schedule();
    });
    return () => {
      active = false;
      if (timer) clearTimeout(timer);
      unsubscribe();
      appState.remove();
      invalidateReminderSyncs(userId);
      const nextSession = sessionRef.current;
      if (!remindsFor(nextSession) || nextSession.user.id !== userId) {
        clearMedicationReminderPlan().catch(() => {});
      }
    };
  }, [isSessionLoading, userId]);

  // A reminder tapped while signed out waits for the next sign-in.
  useEffect(() => {
    const unsubscribe = onReminderOpened(reminder => {
      if (remindsFor(sessionRef.current)) onOpenRef.current(reminder);
      else pendingOpen.current = reminder;
    });
    return unsubscribe;
  }, []);

  useEffect(() => {
    if (isSessionLoading || userId === null) return;
    let active = true;
    consumeLaunchReminder()
      .then(launched => {
        const reminder = launched ?? pendingOpen.current;
        pendingOpen.current = null;
        if (active && reminder) onOpenRef.current(reminder);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [isSessionLoading, userId]);
}
