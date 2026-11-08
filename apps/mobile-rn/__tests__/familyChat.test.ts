import {
  FamilyChatSocket,
  getFamilyChatMessages,
  type FamilyChatMessage,
} from '../src/api/familyChat';
import * as http from '../src/api/http';
import { sentStompFrames } from '../test-utils/stompTestUtils';

class MockWebSocket {
  static readonly OPEN = 1;
  readyState = MockWebSocket.OPEN;
  send = jest.fn();
  close = jest.fn(() => this.onclose?.());
  onopen?: () => void;
  onmessage?: (event: { data: string }) => void;
  onerror?: () => void;
  onclose?: () => void;
}

describe('FamilyChatSocket', () => {
  const OriginalWebSocket = globalThis.WebSocket;

  afterEach(() => {
    globalThis.WebSocket = OriginalWebSocket;
    jest.restoreAllMocks();
  });

  it('connects, subscribes, receives and sends family messages', () => {
    globalThis.WebSocket = MockWebSocket as unknown as typeof WebSocket;
    const socket = new FamilyChatSocket();
    const received: FamilyChatMessage[] = [];
    const connected = jest.fn();
    const disconnected = jest.fn();

    socket.connect('access-token-test', 12, {
      onConnected: connected,
      onDisconnected: disconnected,
      onMessage: message => received.push(message),
      onError: jest.fn(),
    });
    const webSocket = (socket as unknown as { socket: MockWebSocket }).socket;
    webSocket.onopen?.();
    expect(sentStompFrames(webSocket.send)[0]).toContain(
      'Authorization:Bearer access-token-test',
    );
    webSocket.onmessage?.({ data: 'CONNECTED\nversion:1.2\n\n\0' });
    expect(connected).toHaveBeenCalledTimes(1);
    expect(sentStompFrames(webSocket.send).join('\n')).toContain(
      'destination:/topic/family/12',
    );

    const message: FamilyChatMessage = {
      id: 21,
      text: 'Cả nhà khỏe không?',
      createdAt: '2026-09-23T09:00:00Z',
      user: { id: 7, name: 'Thành viên RN' },
    };
    webSocket.onmessage?.({
      data: `MESSAGE\ndestination:/topic/family/12\n\n${JSON.stringify({
        ...message,
        id: undefined,
        _id: 21,
        user: { ...message.user, id: undefined, _id: 7 },
      })}\0`,
    });
    expect(received).toEqual([message]);
    expect(socket.send(12, 'Con khỏe')).toBe(true);
    expect(sentStompFrames(webSocket.send).at(-1)).toContain(
      'destination:/app/chat.sendMessage',
    );
    expect(sentStompFrames(webSocket.send).at(-1)).toContain('"familyId":12');

    socket.disconnect();
    expect(sentStompFrames(webSocket.send).at(-1)).toContain('DISCONNECT\n');
    expect(webSocket.close).toHaveBeenCalledTimes(1);
    expect(disconnected).not.toHaveBeenCalled();
  });

  it('normalizes backend _id fields in REST history', async () => {
    jest.spyOn(http, 'requestJson').mockResolvedValueOnce({
      content: [
        {
          _id: 21,
          text: 'Tin thử',
          createdAt: '2026-09-23T09:00:00Z',
          user: { _id: 7, name: 'Thành viên RN' },
        },
      ],
      number: 0,
      totalPages: 1,
      totalElements: 1,
      last: true,
    });
    const page = await getFamilyChatMessages('test-token', 12);
    expect(page.content[0]).toMatchObject({ id: 21, user: { id: 7 } });
  });
});
