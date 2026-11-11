import { requestJson } from './http';

export type AiChatConsent = {
  granted: boolean;
  id?: number | null;
  purpose: string;
  noticeVersion?: string | null;
  grantedAt?: string | null;
  expiresAt?: string | null;
  revokedAt?: string | null;
  historyRetentionDays?: number;
  providerName?: string;
  providerProcessingRegion?: string;
  providerRetentionNotice?: string;
};

export type AiChatSession = {
  id: number;
  title: string;
  status: string;
  createdAt: string;
  updatedAt: string;
};

export type AiChatMessage = {
  id: number;
  sessionId: number;
  role: 'USER' | 'ASSISTANT';
  content: string;
  structured?: AiChatStructured | null;
  createdAt: string;
};

type PageResponse<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number; last: boolean };

export type AiChatAction = { type: string; label: string };
export type AiChatSource = { ref: string; title: string; url: string; reviewedAt: string };
export type AiChatStructured = {
  schemaVersion?: string;
  intent?: string;
  summary: string;
  advice: string[];
  riskLevel: 'low' | 'medium' | 'high' | 'emergency';
  followUpQuestions: string[];
  recommendedActions: AiChatAction[];
  safety: {
    needsDoctor: boolean;
    needsEmergency: boolean;
    disclaimer: string;
  };
  sourceRefs?: string[];
  contextUsed?: 'NONE' | 'KNOWLEDGE' | 'PROFILE_FACTS';
  sources?: AiChatSource[];
};

export type AiChatReply = {
  reply: string;
  id?: number;
  messageId?: number;
  conversationId?: number;
  structured?: AiChatStructured | null;
};

export function newAiChatOperationKey() {
  return `ai-chat-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 14)}`;
}

export function getAiChatConsent(accessToken: string) {
  return requestJson<AiChatConsent>('/chat/consents', { accessToken });
}

export function getAiChatSessions(accessToken: string) {
  return requestJson<AiChatSession[]>('/chat/sessions', { accessToken });
}

export function getAiChatMessages(accessToken: string, sessionId: number) {
  return requestJson<PageResponse<AiChatMessage>>(
    `/chat/sessions/${sessionId}/messages?page=0&size=100`,
    { accessToken },
  );
}

export function deleteAiChatSession(accessToken: string, sessionId: number) {
  return requestJson<void>(`/chat/sessions/${sessionId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function grantAiChatConsent(accessToken: string, idempotencyKey?: string) {
  return requestJson<AiChatConsent>('/chat/consents', {
    method: 'POST',
    accessToken,
    idempotencyKey: idempotencyKey ?? newAiChatOperationKey(),
    body: { noticeVersion: 'ai-chat-notice.v2', acknowledged: true },
  });
}

export function revokeAiChatConsent(accessToken: string, consentId: number) {
  return requestJson<void>(`/chat/consents/${consentId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function sendAiChatMessage(
  accessToken: string,
  message: string,
  conversationId?: number,
  idempotencyKey?: string,
) {
  return requestJson<AiChatReply>('/chat/send', {
    method: 'POST',
    accessToken,
    idempotencyKey: idempotencyKey ?? newAiChatOperationKey(),
    body: { mode: 'GENERAL', message, conversationId },
  });
}
