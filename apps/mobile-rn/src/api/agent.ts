import { requestJson } from './http';

export type AgentRun = {
  runId: number;
  conversationId: number;
  status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
  /** `THINKING` or the name of the tool at work. */
  stage?: string | null;
  reply?: string | null;
  followUpQuestions: string[];
  needsDoctor: boolean;
  needsEmergency: boolean;
  incomplete: boolean;
  draftIds: number[];
  errorCode?: string | null;
};

export type AgentMessage = {
  message: string;
  profileId: number;
  conversationId?: number;
  prescriptionDraftId?: number;
};

/** Answers with a running turn; the same key always gives the same turn. */
export function sendAgentMessage(
  accessToken: string,
  body: AgentMessage,
  idempotencyKey: string,
  familyId?: number | null,
) {
  return requestJson<AgentRun>('/agent/messages', {
    method: 'POST',
    accessToken,
    familyId,
    body,
    idempotencyKey,
  });
}

export function getAgentRun(
  accessToken: string,
  runId: number,
  familyId?: number | null,
) {
  return requestJson<AgentRun>(`/agent/runs/${runId}`, {
    accessToken,
    familyId,
  });
}

export function cancelAgentRun(
  accessToken: string,
  runId: number,
  familyId?: number | null,
) {
  return requestJson<AgentRun>(`/agent/runs/${runId}/cancel`, {
    method: 'POST',
    accessToken,
    familyId,
  });
}
