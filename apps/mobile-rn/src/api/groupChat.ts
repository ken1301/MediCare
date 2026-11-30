import { WS_URL } from '../config/runtime';
import { encodeStompFrame as frame } from './stompFrame';
import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type GroupChatUser = {
  id: number;
  name: string;
  avatar?: string;
  role?: string;
};

export type GroupChatMessage = {
  id: number;
  text: string;
  createdAt: string;
  user: GroupChatUser;
};

type WireGroupChatMessage = Omit<GroupChatMessage, 'id' | 'user'> & {
  id?: number;
  _id?: number;
  user: Omit<GroupChatUser, 'id'> & { id?: number; _id?: number };
};

function normalizeGroupChatMessage(
  message: WireGroupChatMessage,
): GroupChatMessage {
  const id = message?.id ?? message?._id;
  const userId = message?.user?.id ?? message?.user?._id;
  if (
    !id ||
    !userId ||
    !Number.isSafeInteger(id) ||
    !Number.isSafeInteger(userId) ||
    id < 1 ||
    userId < 1 ||
    typeof message.text !== 'string' ||
    typeof message.createdAt !== 'string' ||
    typeof message.user.name !== 'string'
  ) {
    throw new Error('Dữ liệu tin nhắn nhóm không hợp lệ.');
  }
  const { name, avatar, role } = message.user;
  return {
    id,
    text: message.text,
    createdAt: message.createdAt,
    user: {
      id: userId,
      name,
      ...(avatar !== undefined ? { avatar } : {}),
      ...(role !== undefined ? { role } : {}),
    },
  };
}

export async function getGroupChatMessages(
  accessToken: string,
  groupId: number,
  page = 0,
) {
  const response = await requestJson<PageResponse<WireGroupChatMessage>>(
    `/communities/${groupId}/messages?page=${page}&size=50`,
    { accessToken },
  );
  return {
    ...response,
    content: response.content.map(normalizeGroupChatMessage),
  };
}

export async function sendGroupChatMessage(
  accessToken: string,
  groupId: number,
  content: string,
) {
  const saved = await requestJson<WireGroupChatMessage>(
    `/communities/${groupId}/messages`,
    {
      method: 'POST',
      accessToken,
      body: { content },
    },
  );
  return normalizeGroupChatMessage(saved);
}

export function reportGroupChatMessage(
  accessToken: string,
  messageId: number,
  reason: string,
) {
  return requestJson<void>(`/communities/messages/${messageId}/report`, {
    method: 'POST',
    accessToken,
    body: { reason },
  });
}

export type GroupChatSocketHandlers = {
  onConnected: () => void;
  onDisconnected: () => void;
  onMessage: (message: GroupChatMessage) => void;
  onError: (message: string) => void;
};

export class GroupChatSocket {
  private socket: WebSocket | null = null;

  connect(
    accessToken: string,
    groupId: number,
    handlers: GroupChatSocketHandlers,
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
            id: `group-${groupId}`,
            destination: `/topic/group/${groupId}`,
            ack: 'auto',
          }),
        );
        handlers.onConnected();
      } else if (parsed.command === 'MESSAGE' && parsed.body) {
        try {
          handlers.onMessage(
            normalizeGroupChatMessage(JSON.parse(parsed.body)),
          );
        } catch {
          handlers.onError('Dữ liệu tin nhắn nhóm không hợp lệ.');
        }
      } else if (parsed.command === 'ERROR') {
        handlers.onError(parsed.body || 'Không thể xử lý tin nhắn nhóm.');
      }
    };
    socket.onerror = () => handlers.onError('Mất kết nối phòng chat nhóm.');
    socket.onclose = () => handlers.onDisconnected();
  }

  disconnect() {
    const socket = this.socket;
    if (!socket) return;
    this.socket = null;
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
