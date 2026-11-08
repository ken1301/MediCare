import { WS_URL } from '../config/runtime';
import { encodeStompFrame as frame } from './stompFrame';
import { requestJson } from './http';

export type FamilyChatUser = {
  id: number;
  name: string;
  avatar?: string;
  role?: string;
};

export type FamilyChatMessage = {
  id: number;
  text: string;
  createdAt: string;
  user: FamilyChatUser;
};

export type FamilyChatPage = {
  content: FamilyChatMessage[];
  number: number;
  totalPages: number;
  totalElements: number;
  last: boolean;
};

type WireFamilyChatMessage = Omit<FamilyChatMessage, 'id' | 'user'> & {
  id?: number;
  _id?: number;
  user: Omit<FamilyChatUser, 'id'> & { id?: number; _id?: number };
};

function normalizeMessage(message: WireFamilyChatMessage): FamilyChatMessage {
  const id = message.id ?? message._id;
  const userId = message.user?.id ?? message.user?._id;
  if (typeof id !== 'number' || typeof userId !== 'number') {
    throw new Error('Dữ liệu tin nhắn gia đình không hợp lệ.');
  }
  return {
    id,
    text: message.text,
    createdAt: message.createdAt,
    user: {
      id: userId,
      name: message.user.name,
      avatar: message.user.avatar,
      role: message.user.role,
    },
  };
}

export async function getFamilyChatMessages(
  accessToken: string,
  familyId: number,
  page = 0,
): Promise<FamilyChatPage> {
  const response = await requestJson<
    Omit<FamilyChatPage, 'content'> & { content: WireFamilyChatMessage[] }
  >(`/families/${familyId}/messages?page=${page}&size=50`, { accessToken });
  return { ...response, content: response.content.map(normalizeMessage) };
}

export type FamilyChatSocketHandlers = {
  onConnected: () => void;
  onDisconnected: () => void;
  onMessage: (message: FamilyChatMessage) => void;
  onError: (message: string) => void;
};

export class FamilyChatSocket {
  private socket: WebSocket | null = null;

  connect(
    accessToken: string,
    familyId: number,
    handlers: FamilyChatSocketHandlers,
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
            id: `family-${familyId}`,
            destination: `/topic/family/${familyId}`,
            ack: 'auto',
          }),
        );
        handlers.onConnected();
      } else if (parsed.command === 'MESSAGE' && parsed.body) {
        try {
          handlers.onMessage(
            normalizeMessage(JSON.parse(parsed.body) as WireFamilyChatMessage),
          );
        } catch {
          handlers.onError('Dữ liệu tin nhắn gia đình không hợp lệ.');
        }
      } else if (parsed.command === 'ERROR') {
        handlers.onError(parsed.body || 'Không thể xử lý tin nhắn gia đình.');
      }
    };
    socket.onerror = () => handlers.onError('Mất kết nối chat gia đình.');
    socket.onclose = () => handlers.onDisconnected();
  }

  send(familyId: number, content: string) {
    if (this.socket?.readyState !== WebSocket.OPEN) return false;
    this.socket.send(
      frame(
        'SEND',
        {
          destination: '/app/chat.sendMessage',
          'content-type': 'application/json',
        },
        JSON.stringify({ familyId, content }),
      ),
    );
    return true;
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
    body: normalized.slice(separator + 2).replace(/\0$/, ''),
  };
}
