import { requestJson } from './http';
import type { PageResponse } from './notifications';
import { WS_URL } from '../config/runtime';
import { encodeStompFrame as frame } from './stompFrame';

export type ConsultationThread = {
  id: number;
  bookingRequestId: number;
  patientId: number;
  patientFullName: string;
  patientAvatarUrl?: string;
  doctorId: number;
  doctorFullName: string;
  doctorAvatarUrl?: string;
  status?: string;
  readOnly?: boolean;
};

export type ConsultationMessage = {
  id: number;
  threadId: number;
  senderId: number;
  senderName: string;
  senderAvatarUrl?: string;
  content: string;
  createdAt: string;
};

export function provisionConsultationThread(
  accessToken: string,
  bookingId: number,
) {
  return requestJson<ConsultationThread>(
    `/bookings/${bookingId}/consultation-thread`,
    { method: 'POST', accessToken },
  );
}

export function getConsultationMessages(
  accessToken: string,
  threadId: number,
  page = 0,
) {
  return requestJson<PageResponse<ConsultationMessage>>(
    `/consultations/threads/${threadId}/messages/v2?page=${page}&size=50`,
    { accessToken },
  );
}

export type ConsultationSocketHandlers = {
  onConnected: () => void;
  onDisconnected: () => void;
  onMessage: (message: ConsultationMessage) => void;
  onError: (message: string) => void;
};

export class ConsultationSocket {
  private socket: WebSocket | null = null;

  connect(
    accessToken: string,
    threadId: number,
    handlers: ConsultationSocketHandlers,
  ) {
    this.disconnect();
    const socket = new WebSocket(WS_URL);
    this.socket = socket;
    socket.onopen = () => {
      socket.send(
        frame('CONNECT', {
          'accept-version': '1.2',
          'heart-beat': '0,0',
          Authorization: `Bearer ${accessToken}`,
        }),
      );
    };
    socket.onmessage = event => {
      const parsed = parseFrame(String(event.data));
      if (!parsed) return;
      if (parsed.command === 'CONNECTED') {
        socket.send(
          frame('SUBSCRIBE', {
            id: `consultation-${threadId}`,
            destination: `/topic/consultation/thread/${threadId}`,
            ack: 'auto',
          }),
        );
        socket.send(
          frame('SUBSCRIBE', {
            id: `consultation-errors-${threadId}`,
            destination: '/user/queue/consultation-errors',
            ack: 'auto',
          }),
        );
        handlers.onConnected();
      } else if (parsed.command === 'MESSAGE' && parsed.body) {
        try {
          const payload = JSON.parse(parsed.body) as ConsultationMessage;
          if (payload.threadId !== threadId) return;
          if ('code' in payload && 'message' in payload) {
            handlers.onError(
              typeof payload.message === 'string'
                ? payload.message
                : 'Không thể gửi tin nhắn.',
            );
          } else if (
            Number.isInteger(payload.id) &&
            typeof payload.content === 'string' &&
            Number.isInteger(payload.senderId)
          ) {
            handlers.onMessage(payload);
          } else {
            handlers.onError('Dữ liệu tin nhắn không hợp lệ.');
          }
        } catch {
          handlers.onError('Dữ liệu tin nhắn không hợp lệ.');
        }
      } else if (parsed.command === 'ERROR' && parsed.body) {
        try {
          const payload = JSON.parse(parsed.body) as { message?: string };
          handlers.onError(payload.message || 'Không thể gửi tin nhắn.');
        } catch {
          handlers.onError('Không thể gửi tin nhắn.');
        }
      }
    };
    socket.onerror = event => {
      const detail = (event as { message?: unknown }).message;
      const status =
        typeof detail === 'string'
          ? /\b(400|401|403|404|429|500|502|503)\b/.exec(detail)?.[1]
          : undefined;
      handlers.onError(
        status
          ? `Không thể kết nối phòng tư vấn (HTTP ${status}).`
          : 'Mất kết nối phòng tư vấn.',
      );
    };
    socket.onclose = () => {
      handlers.onDisconnected();
    };
  }

  send(threadId: number, content: string) {
    if (this.socket?.readyState !== WebSocket.OPEN) return false;
    this.socket.send(
      frame(
        'SEND',
        {
          destination: `/app/consultation/thread/${threadId}`,
          'content-type': 'application/json',
        },
        JSON.stringify({ content }),
      ),
    );
    return true;
  }

  disconnect() {
    const socket = this.socket;
    if (!socket) return;
    this.socket = null;
    // A deliberate navigation/room switch must not schedule a reconnect.
    socket.onopen = null;
    socket.onmessage = null;
    socket.onerror = null;
    socket.onclose = null;
    if (socket.readyState === WebSocket.OPEN) {
      socket.send(frame('DISCONNECT', {}));
    }
    socket.close();
  }
}

function parseFrame(payload: string) {
  const normalized = payload.replace(/^\n+/, '');
  const separator = normalized.indexOf('\n\n');
  if (separator < 0) return null;
  const headerLines = normalized.slice(0, separator).split('\n');
  return {
    command: headerLines.shift() || '',
    headers: Object.fromEntries(
      headerLines.map(line => {
        const index = line.indexOf(':');
        return index < 0
          ? [line, '']
          : [line.slice(0, index), line.slice(index + 1)];
      }),
    ),
    body: normalized.slice(separator + 2).replace(/\0$/, ''),
  };
}
