type SyncListener = () => void;
const listeners = new Set<SyncListener>();

/** Medication changes call this so the local alarms follow the new schedule. */
export function requestReminderSync() {
  listeners.forEach(listener => listener());
}

export function subscribeReminderSync(listener: SyncListener) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}
