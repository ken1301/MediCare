import { GroupChatSocket, type GroupChatMessage } from '../src/api/groupChat';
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

describe('GroupChatSocket', () => {
  const OriginalWebSocket = globalThis.WebSocket;

  afterEach(() => {
    globalThis.WebSocket = OriginalWebSocket;
    jest.restoreAllMocks();
  });

  it('connects with STOMP, subscribes, receives and sends group messages', () => {
    globalThis.WebSocket = MockWebSocket as unknown as typeof WebSocket;
    const socket = new GroupChatSocket();
    const received: GroupChatMessage[] = [];
    const connected = jest.fn();
    const disconnected = jest.fn();

    socket.connect('access-token-test', 22, {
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
      'destination:/topic/group/22',
    );

    const message: GroupChatMessage = {
      id: 17,
      text: 'Xin chào nhóm',
      createdAt: '2026-09-23T09:00:00Z',
      user: { id: 7, name: 'Thành viên RN' },
    };
    webSocket.onmessage?.({
      data: `MESSAGE\ndestination:/topic/group/22\n\n${JSON.stringify(
        message,
      )}\0`,
    });
    expect(received).toEqual([message]);
    expect(socket.send(22, 'Cảm ơn')).toBe(true);
    expect(sentStompFrames(webSocket.send).at(-1)).toContain(
      'destination:/app/group/22',
    );

    socket.disconnect();
    expect(sentStompFrames(webSocket.send).at(-1)).toContain('DISCONNECT\n');
    expect(webSocket.close).toHaveBeenCalledTimes(1);
    expect(disconnected).not.toHaveBeenCalled();
  });
});
