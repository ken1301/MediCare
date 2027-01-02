import { useRef, useState } from 'react';
import {
  confirmActionDraft,
  createActionDraft,
  getActionDraft,
  type ActionDraft,
} from '../api/actionDrafts';
import { ApiError } from '../api/http';
import type { MedicationCreateRequest } from '../api/medication';

const CHANGED = 'Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.';
const NOT_CHECKED = 'Chưa đối chiếu được đơn. Kiểm tra kết nối rồi thử lại.';
const NO_ANSWER =
  'Chưa nhận được trả lời từ máy chủ. Bấm lưu lại, app sẽ không tạo thuốc trùng.';

export type PrepareResult =
  | { outcome: 'ready' }
  /** The draft being replaced had already been saved. */
  | { outcome: 'alreadySaved'; draft: ActionDraft }
  | { outcome: 'failed'; message: string };

export type ConfirmResult =
  | { outcome: 'saved'; draft: ActionDraft }
  | { outcome: 'expired' }
  /** The card stays open and shows why. */
  | { outcome: 'open' };

/**
 * The server-side draft behind the prescription check. The draft is saved at
 * most once, so every retry goes back to the same draft.
 */
export function usePrescriptionDraft({
  accessToken,
  profileId,
  familyId,
  initialDraft,
}: {
  accessToken: string;
  profileId?: number | null;
  familyId?: number | null;
  /** A pending draft prepared elsewhere, such as by the care agent. */
  initialDraft?: ActionDraft;
}) {
  const [draft, setDraft] = useState<ActionDraft | null>(initialDraft ?? null);
  const [error, setError] = useState<string | null>(null);
  const busy = useRef(false);

  async function exclusive<T>(work: () => Promise<T>): Promise<T | null> {
    if (busy.current) return null;
    busy.current = true;
    setError(null);
    try {
      return await work();
    } finally {
      busy.current = false;
    }
  }

  /** Shows what the server has now; anything but a pending draft closes it. */
  async function refresh(id: number) {
    const current = await getActionDraft(accessToken, id, familyId);
    if (current.status === 'PENDING') {
      setDraft(current);
      setError(CHANGED);
      return { outcome: 'open' } as const;
    }
    setDraft(null);
    return current.status === 'CONFIRMED'
      ? ({ outcome: 'saved', draft: current } as const)
      : ({ outcome: 'expired' } as const);
  }

  /** `remember` must store the draft number before the check counts. */
  function prepare(
    medications: MedicationCreateRequest[],
    replacesDraftId: number | undefined,
    remember: (draftId: number) => Promise<void>,
  ) {
    return exclusive<PrepareResult>(async () => {
      let created: ActionDraft;
      setDraft(null);
      const create = (replaces?: number) =>
        createActionDraft(
          accessToken,
          profileId!,
          { type: 'MEDICATION_BATCH', replacesDraftId: replaces, medications },
          familyId,
        );
      try {
        created = await create(replacesDraftId).catch(cause => {
          // A draft the server no longer has cannot be replaced.
          const isGone = cause instanceof ApiError && cause.status === 404;
          if (!replacesDraftId || !isGone) throw cause;
          return create();
        });
      } catch (cause) {
        if (replacesDraftId && isConflict(cause)) {
          const previous = await getActionDraft(
            accessToken,
            replacesDraftId,
            familyId,
          ).catch(() => null);
          if (previous?.status === 'CONFIRMED') {
            return { outcome: 'alreadySaved', draft: previous };
          }
        }
        return {
          outcome: 'failed',
          message: cause instanceof ApiError ? cause.message : NOT_CHECKED,
        };
      }
      try {
        await remember(created.id);
      } catch {
        return {
          outcome: 'failed',
          message:
            'Không lưu được bản nháp an toàn trên máy. Chưa lưu thuốc, vui lòng thử lại.',
        };
      }
      if (!created.check) {
        return { outcome: 'failed', message: NOT_CHECKED };
      }
      setDraft(created);
      return { outcome: 'ready' };
    });
  }

  function confirm(acknowledgedAllergyItems: number[]) {
    return exclusive<ConfirmResult>(async () => {
      if (!draft) return { outcome: 'open' };
      try {
        const saved = await confirmActionDraft(
          accessToken,
          draft.id,
          {
            acceptedCheckHash: draft.check?.checkHash,
            acknowledgedAllergyItems,
          },
          familyId,
        );
        setDraft(null);
        return { outcome: 'saved', draft: saved };
      } catch (cause) {
        if (isConflict(cause)) {
          try {
            return await refresh(draft.id);
          } catch {
            setError(NO_ANSWER);
            return { outcome: 'open' };
          }
        }
        setError(
          cause instanceof ApiError && cause.status >= 400 && cause.status < 500
            ? cause.message
            : NO_ANSWER,
        );
        return { outcome: 'open' };
      }
    });
  }

  function close() {
    setDraft(null);
    setError(null);
  }

  return { draft, error, prepare, confirm, close };
}

function isConflict(cause: unknown) {
  return cause instanceof ApiError && cause.status === 409;
}
