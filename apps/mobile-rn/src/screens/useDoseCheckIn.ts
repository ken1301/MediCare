import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError } from '../api/http';
import { checkInMedication } from '../api/medication';

export type DoseStatus = 'TAKEN' | 'PENDING';
export type DoseRef = { id: number; name: string };
export type DoseNotice =
  | { kind: 'taken'; doses: DoseRef[] }
  | { kind: 'error'; message: string };

type Marks = Record<number, DoseStatus>;

/** How long "Hoàn tác" stays up; the ticked box itself can be tapped after that. */
const UNDO_MS = 8000;

/**
 * Ticks doses at once on screen, then saves them. A dose that could not be
 * saved goes back to how it was, with the reason in `notice`.
 */
export function useDoseCheckIn({
  accessToken,
  profileId,
  familyId,
}: {
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
}) {
  const [marks, setMarks] = useState<Marks>({});
  const [notice, setNotice] = useState<DoseNotice | null>(null);
  const busy = useRef(new Set<number>());
  const generation = useRef(0);

  useEffect(() => {
    const saving = busy.current;
    setMarks({});
    setNotice(null);
    return () => {
      generation.current += 1;
      saving.clear();
    };
  }, [profileId, familyId]);

  useEffect(() => {
    if (notice?.kind !== 'taken') return undefined;
    const timer = setTimeout(() => setNotice(null), UNDO_MS);
    return () => clearTimeout(timer);
  }, [notice]);

  async function mark(requested: DoseRef[], status: DoseStatus) {
    const doses = requested.filter(dose => !busy.current.has(dose.id));
    if (!doses.length) return;
    const started = generation.current;
    const before = marks;
    doses.forEach(dose => busy.current.add(dose.id));
    setNotice(null);
    setMarks(current => ({
      ...current,
      ...Object.fromEntries(doses.map(dose => [dose.id, status])),
    }));

    const saved: DoseRef[] = [];
    let failure: unknown;
    // One at a time: doses of a family can draw on the same cabinet stock.
    for (const dose of doses) {
      try {
        await checkInMedication(accessToken, dose.id, status, familyId);
        saved.push(dose);
      } catch (error) {
        failure = error;
      }
      if (generation.current !== started) return;
      busy.current.delete(dose.id);
    }

    const failed = doses.filter(dose => !saved.includes(dose));
    if (failed.length) {
      setMarks(current => {
        const next = { ...current };
        failed.forEach(({ id }) => {
          if (before[id]) next[id] = before[id];
          else delete next[id];
        });
        return next;
      });
      const names = failed.map(dose => dose.name).join(', ');
      setNotice({
        kind: 'error',
        // Without an answer the server may still have saved it.
        message:
          failure instanceof ApiError
            ? `Chưa ghi được ${names}. ${failure.message}`
            : `Chưa rõ đã ghi được ${names} chưa. Kiểm tra mạng rồi đánh dấu lại.`,
      });
    } else if (status === 'TAKEN') {
      setNotice({ kind: 'taken', doses: saved });
    }
  }

  /** Call when fresh data arrived: only doses still being saved keep their mark. */
  const forgetSaved = useCallback(() => {
    setMarks(current =>
      Object.fromEntries(
        Object.entries(current).filter(([id]) => busy.current.has(Number(id))),
      ),
    );
  }, []);

  return {
    marks,
    notice,
    mark,
    forgetSaved,
    dismissNotice: () => setNotice(null),
    undo: () => {
      if (notice?.kind === 'taken') mark(notice.doses, 'PENDING');
    },
  };
}
