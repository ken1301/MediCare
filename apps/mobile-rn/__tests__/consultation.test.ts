import {
  ConsultationSocket,
  type ConsultationMessage,
} from '../src/api/consultation';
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

describe('ConsultationSocket', () => {
  const OriginalWebSocket = globalThis.WebSocket;

  afterEach(() => {
    globalThis.WebSocket = OriginalWebSocket;
    jest.restoreAllMocks();
  });

  it('connects with STOMP, subscribes, receives and sends consultation messages', () => {
    globalThis.WebSocket = MockWebSocket as unknown as typeof WebSocket;
    const socket = new ConsultationSocket();
    const received: ConsultationMessage[] = [];
    const connected = jest.fn();
    const disconnected = jest.fn();
    const handlers = {
      onConnected: connected,
      onDisconnected: disconnected,
      onMessage: (message: ConsultationMessage) => received.push(message),
      onError: jest.fn(),
    };

    socket.connect('access-token-test', 41, handlers);
    const instance = (globalThis.WebSocket as unknown as jest.Mock).mock
      ?.instances?.[0] as MockWebSocket | undefined;
    const webSocket =
      instance ?? (socket as unknown as { socket: MockWebSocket }).socket;
    webSocket.onopen?.();
    expect(sentStompFrames(webSocket.send)[0]).toContain('CONNECT\n');
    expect(sentStompFrames(webSocket.send)[0]).toContain(
      'Authorization:Bearer access-token-test',
    );
    webSocket.onmessage?.({ data: 'CONNECTED\nversion:1.2\n\n\0' });
    expect(connected).toHaveBeenCalledTimes(1);
    expect(sentStompFrames(webSocket.send).join('\n')).toContain(
      'destination:/topic/consultation/thread/41',
    );

    const message: ConsultationMessage = {
      id: 9,
      threadId: 41,
      senderId: 7,
      senderName: 'Bác sĩ RN',
      content: 'Xin chào',
      createdAt: '2026-09-23T09:00:00Z',
    };
    webSocket.onmessage?.({
      data: `MESSAGE\ndestination:/topic/consultation/thread/41\n\n${JSON.stringify(
        message,
      )}\0`,
    });
    webSocket.onmessage?.({
      data: 'MESSAGE\ndestination:/user/queue/consultation-errors\n\n{"threadId":41,"code":"CONSULTATION_INTERNAL_ERROR","message":"Thử lại"}\0',
    });
    expect(handlers.onError).toHaveBeenCalledWith('Thử lại');
    expect(received).toEqual([message]);
    expect(socket.send(41, 'Cảm ơn bác sĩ')).toBe(true);
    expect(sentStompFrames(webSocket.send).at(-1)).toContain(
      '"content":"Cảm ơn bác sĩ"',
    );

    socket.disconnect();
    expect(sentStompFrames(webSocket.send).at(-1)).toContain('DISCONNECT\n');
    expect(webSocket.close).toHaveBeenCalledTimes(1);
    expect(disconnected).not.toHaveBeenCalled();
  });
});
