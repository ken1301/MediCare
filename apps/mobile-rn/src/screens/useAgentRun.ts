import { useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';
import {
  cancelAgentRun,
  getAgentRun,
  sendAgentMessage,
  type AgentMessage,
  type AgentRun,
} from '../api/agent';
import { ApiError } from '../api/http';

const POLL_MS = 1000;
/** The server stops a turn after 60 seconds; the rest covers its queue. */
const GIVE_UP_MS = 75_000;
const FAILED_POLLS_BEFORE_NOTICE = 3;

const NOT_SENT = 'Chưa gửi được. Kiểm tra kết nối rồi thử lại.';
const BUSY = 'Trợ lý đang bận. Thử lại sau ít phút.';
const NO_ANSWER =
  'Mất kết nối nên chưa nhận được câu trả lời. Kiểm tra mạng rồi thử lại.';
const TOO_LONG =
  'Việc này lâu hơn dự kiến nên đã dừng. Bạn thử lại hoặc hỏi ngắn hơn.';
const FAILED = 'Có lỗi khi xử lý. Bạn thử lại nhé.';
const CONSENT_ENDED = 'Quyền xem hồ sơ đã kết thúc.';

const RUN_ERRORS: Record<string, string> = {
  AI_UNAVAILABLE: 'Trợ lý chưa trả lời được. Bạn thử lại nhé.',
  TIMEOUT: TOO_LONG,
  BUSY,
  ACCESS_LOST: 'Bạn không còn quyền với hồ sơ này.',
  CONSENT_REVOKED: CONSENT_ENDED,
};

const STAGES: Record<string, string> = {
  THINKING: 'Đang suy nghĩ…',
  get_medication_schedule: 'Đang xem lịch thuốc…',
  get_dose_history: 'Đang xem lịch sử uống…',
  find_doctor_slots: 'Đang tìm bác sĩ còn chỗ…',
  check_prescription: 'Đang đối chiếu đơn…',
  prepare_medication_draft: 'Đang soạn lịch thuốc…',
  prepare_booking_draft: 'Đang soạn phiếu khám…',
};

export type AgentTurn = {
  key: string;
  question: string;
  /** The finished turn; left out while it runs or when it was never sent. */
  run?: AgentRun;
  error?: string;
  canRetry: boolean;
  /** Asked without the scanned prescription: the server no longer has it. */
  lostPrescription?: boolean;
};

/** One question on its way: what was sent, so a resend can repeat it exactly. */
type Job = {
  turnKey: string;
  idempotencyKey: string;
  body: AgentMessage;
  startedAt: number;
  runId?: number;
  failedPolls: number;
  isPolling: boolean;
  wantsStop: boolean;
};

/**
 * Sends one question at a time to the care agent and follows it to its answer.
 * Leaving the screen stops the turn: nobody would see the answer.
 */
export function useAgentRun(options: {
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  /** Attached when a conversation starts; the server remembers it after that. */
  prescriptionDraftId?: number;
  /** That draft was saved, replaced or expired; do not pass it again. */
  onPrescriptionLost?: () => void;
  onConsentLost: () => void;
}) {
  const [turns, setTurns] = useState<AgentTurn[]>([]);
  const [stageText, setStageText] = useState<string | null>(null);
  const [isReconnecting, setReconnecting] = useState(false);
  // A renewed access token must not restart or repeat anything.
  const latest = useRef(options);
  latest.current = options;
  const active = useRef<Job | null>(null);
  /** An unanswered request; only repeating it exactly cannot ask twice. */
  const unanswered = useRef<Job | null>(null);
  const conversationId = useRef<number | undefined>(undefined);
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  const isMounted = useRef(true);
  const isInBackground = useRef(false);

  function cancelOnServer(runId: number) {
    const { accessToken, familyId } = latest.current;
    return cancelAgentRun(accessToken, runId, familyId);
  }

  function finish(job: Job, patch: Partial<AgentTurn>) {
    if (active.current !== job) return;
    active.current = null;
    clearTimeout(timer.current);
    if (!isMounted.current) return;
    setStageText(null);
    setReconnecting(false);
    setTurns(current =>
      current.map(turn =>
        turn.key === job.turnKey ? { ...turn, ...patch } : turn,
      ),
    );
  }

  /** Ends the turn for anything but a running one. */
  function settle(job: Job, run: AgentRun) {
    if (run.status !== 'FAILED') {
      finish(job, { run, canRetry: false });
      return;
    }
    const code = run.errorCode ?? '';
    finish(job, {
      error: RUN_ERRORS[code] ?? FAILED,
      canRetry: code !== 'ACCESS_LOST' && code !== 'CONSENT_REVOKED',
    });
    if (code === 'CONSENT_REVOKED') latest.current.onConsentLost();
  }

  function refuse(job: Job, cause: ApiError) {
    if (cause.status === 403) {
      finish(job, { error: CONSENT_ENDED, canRetry: false });
      latest.current.onConsentLost();
      return;
    }
    // The conversation ended or is stuck; the next question starts a new one.
    if (cause.status === 409) conversationId.current = undefined;
    finish(job, { error: cause.message, canRetry: true });
  }

  function schedule(job: Job) {
    clearTimeout(timer.current);
    if (isInBackground.current) return;
    timer.current = setTimeout(() => poll(job), POLL_MS);
  }

  async function poll(job: Job) {
    if (active.current !== job || !job.runId || job.isPolling) return;
    job.isPolling = true;
    const { accessToken, familyId } = latest.current;
    let run: AgentRun | undefined;
    try {
      run = await getAgentRun(accessToken, job.runId, familyId);
      job.failedPolls = 0;
    } catch (cause) {
      if (active.current !== job) return;
      if (isRefusal(cause)) {
        refuse(job, cause);
        return;
      }
      job.failedPolls += 1;
    } finally {
      job.isPolling = false;
    }
    if (active.current !== job) return;
    if (run && run.status !== 'RUNNING') {
      settle(job, run);
      return;
    }
    const isLate = Date.now() - job.startedAt > GIVE_UP_MS;
    if (isLate && run) {
      stopRun(job, { error: TOO_LONG, canRetry: true });
      return;
    }
    if (isLate && job.failedPolls >= FAILED_POLLS_BEFORE_NOTICE) {
      // The server may well have answered: a retry asks for that answer.
      unanswered.current = job;
      finish(job, { error: NO_ANSWER, canRetry: true });
      return;
    }
    setReconnecting(job.failedPolls >= FAILED_POLLS_BEFORE_NOTICE);
    if (run && !job.wantsStop) setStageText(stageLabel(run.stage));
    schedule(job);
  }

  /** An answer that arrived before the stop is still shown. */
  async function stopRun(job: Job, otherwise: Partial<AgentTurn>) {
    clearTimeout(timer.current);
    const run = await cancelOnServer(job.runId!).catch(() => null);
    if (run?.status === 'COMPLETED') settle(job, run);
    else finish(job, otherwise);
  }

  const stopped = (job: Job): Partial<AgentTurn> => ({
    run: {
      runId: job.runId ?? 0,
      conversationId: conversationId.current ?? 0,
      status: 'CANCELLED',
      followUpQuestions: [],
      needsDoctor: false,
      needsEmergency: false,
      incomplete: false,
      draftIds: [],
    },
    canRetry: false,
  });

  async function start(job: Job) {
    active.current = job;
    unanswered.current = null;
    setStageText('Đang gửi…');
    const { accessToken, familyId } = latest.current;
    let run: AgentRun;
    try {
      run = await sendAgentMessage(
        accessToken,
        job.body,
        job.idempotencyKey,
        familyId,
      );
    } catch (cause) {
      if (job.wantsStop) {
        finish(job, stopped(job));
      } else if (isPrescriptionRefused(job, cause)) {
        // Without this, every question would fail until the screen closes.
        askWithoutPrescription(job);
      } else if (isRefusal(cause)) {
        refuse(job, cause);
      } else if (cause instanceof ApiError && cause.status === 503) {
        // This key would only repeat the refusal.
        finish(job, { error: BUSY, canRetry: true });
      } else {
        unanswered.current = job;
        finish(job, { error: NOT_SENT, canRetry: true });
      }
      return;
    }
    if (!isMounted.current) {
      if (run.status === 'RUNNING') cancelOnServer(run.runId).catch(() => {});
      return;
    }
    job.runId = run.runId;
    // A slow send is not a slow answer.
    job.startedAt = Date.now();
    conversationId.current = run.conversationId;
    if (run.status !== 'RUNNING') {
      settle(job, run);
    } else if (job.wantsStop) {
      stopRun(job, stopped(job));
    } else {
      setStageText(stageLabel(run.stage));
      schedule(job);
    }
  }

  function askWithoutPrescription(job: Job) {
    if (!isMounted.current) return;
    latest.current.onPrescriptionLost?.();
    setTurns(current =>
      current.map(turn =>
        turn.key === job.turnKey ? { ...turn, lostPrescription: true } : turn,
      ),
    );
    const { message, profileId } = job.body;
    start({ ...job, idempotencyKey: makeKey(), body: { message, profileId } });
  }

  function newJob(turnKey: string, message: string): Job {
    const { profileId, prescriptionDraftId } = latest.current;
    const body: AgentMessage = { message, profileId };
    if (conversationId.current) {
      body.conversationId = conversationId.current;
    } else if (prescriptionDraftId) {
      body.prescriptionDraftId = prescriptionDraftId;
    }
    return {
      turnKey,
      idempotencyKey: makeKey(),
      body,
      startedAt: Date.now(),
      failedPolls: 0,
      isPolling: false,
      wantsStop: false,
    };
  }

  function send(question: string) {
    const text = question.trim();
    if (!text || active.current) return;
    const turnKey = makeKey();
    setTurns(current => [
      ...current,
      { key: turnKey, question: text, canRetry: false },
    ]);
    start(newJob(turnKey, text));
  }

  /** Sends the last question again. */
  function retry() {
    const turn = turns[turns.length - 1];
    if (!turn?.canRetry || active.current) return;
    setTurns(current =>
      current.map(item =>
        item.key === turn.key
          ? { ...item, error: undefined, canRetry: false }
          : item,
      ),
    );
    const lost = unanswered.current;
    start(
      lost?.turnKey === turn.key
        ? {
            ...lost,
            startedAt: Date.now(),
            failedPolls: 0,
            wantsStop: false,
          }
        : newJob(turn.key, turn.question),
    );
  }

  function stop() {
    const job = active.current;
    if (!job || job.wantsStop) return;
    job.wantsStop = true;
    setStageText('Đang dừng…');
    // Before the server answered there is no turn to stop yet.
    if (job.runId) stopRun(job, stopped(job));
  }

  const pollNow = useRef(poll);
  pollNow.current = poll;
  useEffect(() => {
    isMounted.current = true;
    const subscription = AppState.addEventListener('change', state => {
      isInBackground.current = state === 'background';
      clearTimeout(timer.current);
      const job = active.current;
      if (isInBackground.current || !job?.runId || job.wantsStop) return;
      pollNow.current(job);
    });
    return () => {
      isMounted.current = false;
      subscription.remove();
      clearTimeout(timer.current);
      const job = active.current;
      active.current = null;
      if (job?.runId) {
        const { accessToken, familyId } = latest.current;
        cancelAgentRun(accessToken, job.runId, familyId).catch(() => {});
      }
    };
  }, []);

  return {
    turns,
    isRunning: stageText !== null,
    stageText,
    isReconnecting,
    send,
    retry,
    stop,
  };
}

function stageLabel(stage?: string | null) {
  return STAGES[stage ?? 'THINKING'] ?? 'Đang xử lý…';
}

/** The server understood the request and said no. */
function isRefusal(cause: unknown): cause is ApiError {
  return cause instanceof ApiError && cause.status >= 400 && cause.status < 500;
}

/** The server no longer has the attached draft; the question itself may be fine. */
function isPrescriptionRefused(job: Job, cause: unknown) {
  return (
    job.body.prescriptionDraftId !== undefined &&
    cause instanceof ApiError &&
    cause.status === 400
  );
}

function makeKey() {
  return `rn-agent-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 10)}`;
}
