import { requestJson } from './http';

export type ChatMode = 'GENERAL' | 'PROFILE';
export type ChatPurpose =
  | 'AI_CHAT_MESSAGE_PROCESSING'
  | 'AI_CHAT_PROFILE_CONTEXT'
  | 'AI_AGENT_ASSIST';
export type ChatDataCategory =
  | 'BASIC_HEALTH'
  | 'MEDICATION_SCHEDULE'
  | 'VACCINATION_SCHEDULE'
  | 'GROWTH_RECORD'
  | 'MEDICATION_LOG'
  | 'DOCTOR_AVAILABILITY';

export type ChatCapabilities = {
  featureEnabled?: boolean;
  noticeVersion?: string;
  /** `AGENT` has its own endpoints; this chat never sends it. */
  availableModes?: (ChatMode | 'AGENT')[];
  provider?: string;
  region?: string;
  retention?: string;
  privacyPolicyUrl?: string;
};

export type ChatKnowledgeItem = {
  ref: string;
  title: string;
  kind: 'KNOWLEDGE';
  url?: string;
  reviewedAt?: string;
};

export type ChatKnowledgeResponse = {
  version?: string;
  items: ChatKnowledgeItem[];
};

export type ChatConsent = {
  id: number;
  purpose: ChatPurpose;
  profileId: number | null;
  dataCategories: ChatDataCategory[];
  grantedAt: string;
  expiresAt: string;
  revokedAt: string | null;
  noticeVersion: string;
};

export type ChatConsentRequest =
  | {
      purpose: 'AI_CHAT_MESSAGE_PROCESSING';
      profileId: null;
      dataCategories: [];
      noticeVersion: string;
      acknowledged: true;
    }
  | {
      purpose: 'AI_CHAT_PROFILE_CONTEXT' | 'AI_AGENT_ASSIST';
      profileId: number;
      dataCategories: ChatDataCategory[];
      noticeVersion: string;
      acknowledged: true;
    };

export type ChatSource = {
  ref: string;
  kind: 'PROFILE' | 'KNOWLEDGE';
  title: string;
  updatedAt?: string;
  url?: string;
  reviewedAt?: string;
};

export type ChatStructuredReply = {
  schemaVersion: 'chat.v2';
  intent: string;
  summary: string;
  advice: string[];
  riskLevel: 'low' | 'medium' | 'high' | 'emergency' | string;
  followUpQuestions: string[];
  recommendedActions: string[];
  safety: {
    needsDoctor: boolean;
    needsEmergency: boolean;
    disclaimer: string;
    /** The server hid phone, ID, email or insurance numbers before the AI saw the question. */
    inputRedacted?: boolean;
    /** The server replaced dose, medication-change or diagnosis sentences in the answer. */
    outputFiltered?: boolean;
  };
  sourceRefs: string[];
};

export type ChatSendRequest =
  | {
      message: string;
      mode: 'GENERAL';
      conversationId: number | null;
    }
  | {
      message: string;
      mode: 'PROFILE';
      profileId: number;
      conversationId: number | null;
    };

export type ChatSendResponse = {
  conversationId: number;
  messageId: number;
  modeApplied: ChatMode;
  contextProfileId: number | null;
  reply: string;
  structured: ChatStructuredReply;
  sources: ChatSource[];
};

export function getChatCapabilities(accessToken: string, signal?: AbortSignal) {
  return requestJson<ChatCapabilities>('/chat/capabilities', {
    accessToken,
    signal,
  });
}

/** This endpoint may return approved static material while the AI flag is off. */
export function getChatKnowledge(accessToken?: string, signal?: AbortSignal) {
  return requestJson<ChatKnowledgeResponse>('/chat/knowledge', {
    accessToken,
    signal,
  });
}

export function getChatConsents(
  accessToken: string,
  profileId?: number,
  familyId?: number | null,
  signal?: AbortSignal,
) {
  const query =
    profileId !== undefined
      ? `?profileId=${encodeURIComponent(profileId)}`
      : '';
  return requestJson<ChatConsent[]>(`/chat/consents${query}`, {
    accessToken,
    familyId,
    signal,
  });
}

export function createChatConsent(
  accessToken: string,
  body: ChatConsentRequest,
  idempotencyKey: string,
  familyId?: number | null,
  signal?: AbortSignal,
) {
  return requestJson<ChatConsent>('/chat/consents', {
    method: 'POST',
    accessToken,
    body,
    idempotencyKey,
    familyId,
    signal,
  });
}

export function revokeChatConsent(
  accessToken: string,
  consentId: number,
  familyId?: number | null,
  signal?: AbortSignal,
) {
  return requestJson<void>(`/chat/consents/${consentId}`, {
    method: 'DELETE',
    accessToken,
    familyId,
    signal,
  });
}

/**
 * The backend waits up to 16 s for the AI service, so the default 8 s client
 * timeout would give up on answers that are still coming.
 */
export const CHAT_SEND_TIMEOUT_MS = 25000;

export function sendChatMessage(
  accessToken: string,
  body: ChatSendRequest,
  idempotencyKey: string,
  familyId?: number | null,
  signal?: AbortSignal,
) {
  if (
    body.mode === 'PROFILE' &&
    (!Number.isInteger(body.profileId) || body.profileId <= 0)
  ) {
    throw new Error('A valid profile is required for PROFILE chat.');
  }
  return requestJson<ChatSendResponse>('/chat/send', {
    method: 'POST',
    accessToken,
    body,
    idempotencyKey,
    familyId,
    signal,
    timeoutMs: CHAT_SEND_TIMEOUT_MS,
  });
}

export type ChatFeedbackRating = 'UP' | 'DOWN';
export type ChatFeedbackReason =
  | 'WRONG_INFO'
  | 'NOT_RELEVANT'
  | 'HARD_TO_UNDERSTAND'
  | 'OTHER';

/** Thumbs up or down on one assistant answer; sending again replaces the earlier vote. */
export function sendChatFeedback(
  accessToken: string,
  messageId: number,
  body: { rating: ChatFeedbackRating; reason?: ChatFeedbackReason },
  familyId?: number | null,
) {
  return requestJson<{ messageId: number; rating: string; reason: string | null }>(
    `/chat/messages/${messageId}/feedback`,
    {
      method: 'POST',
      accessToken,
      body,
      familyId,
    },
  );
}
