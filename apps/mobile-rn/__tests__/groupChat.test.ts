import {
  getGroupChatMessages,
  GroupChatSocket,
  sendGroupChatMessage,
  type GroupChatMessage,
} from '../src/api/groupChat';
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

  it('connects with STOMP, subscribes and normalizes incoming group messages', () => {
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
    const wire = {
      _id: message.id,
      text: message.text,
      createdAt: message.createdAt,
      user: { _id: message.user.id, name: message.user.name },
    };
    webSocket.onmessage?.({
      data: `MESSAGE\ndestination:/topic/group/22\n\n${JSON.stringify(wire)}\0`,
    });
    expect(received).toEqual([message]);
    socket.disconnect();
    expect(sentStompFrames(webSocket.send).at(-1)).toContain('DISCONNECT\n');
    expect(webSocket.close).toHaveBeenCalledTimes(1);
    expect(disconnected).not.toHaveBeenCalled();
  });

  it('uses backend _id consistently across paged history and the HTTP acknowledgement', async () => {
    const wire = {
      _id: 17,
      text: 'Xin chào nhóm',
      createdAt: '2026-09-23T09:00:00Z',
      user: { _id: 7, name: 'Thành viên RN' },
    };
    const fetchMock = jest
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        text: async () =>
          JSON.stringify({
            success: true,
            data: { content: [wire], page: 2, last: false },
          }),
      } as Response)
      .mockResolvedValueOnce({
        ok: true,
        status: 201,
        text: async () => JSON.stringify({ success: true, data: wire }),
      } as Response);
    const page = await getGroupChatMessages('synthetic-token', 22, 2);
    const saved = await sendGroupChatMessage('synthetic-token', 22, wire.text);
    expect(fetchMock.mock.calls[0][0]).toMatch(
      /\/communities\/22\/messages\?page=2&size=50$/,
    );
    expect(page).toMatchObject({ page: 2, last: false, content: [saved] });
    expect(saved).toEqual({
      id: 17,
      text: wire.text,
      createdAt: wire.createdAt,
      user: { id: 7, name: 'Thành viên RN' },
    });
  });
});
